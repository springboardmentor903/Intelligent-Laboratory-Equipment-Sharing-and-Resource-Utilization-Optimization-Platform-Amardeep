package com.labresource.platform.billing.service;

import com.labresource.platform.billing.dto.CostAllocationDto;
import com.labresource.platform.billing.entity.UsageCharge;
import com.labresource.platform.billing.repository.UsageChargeRepository;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.institution.entity.Department;
import com.labresource.platform.institution.repository.DepartmentRepository;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.repository.WorkOrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class CostAllocationService {

    private final UsageChargeRepository chargeRepository;
    private final EquipmentRepository equipmentRepository;
    private final DepartmentRepository departmentRepository;
    private final WorkOrderRepository workOrderRepository;

    public CostAllocationService(
            UsageChargeRepository chargeRepository,
            EquipmentRepository equipmentRepository,
            DepartmentRepository departmentRepository,
            WorkOrderRepository workOrderRepository) {
        this.chargeRepository = chargeRepository;
        this.equipmentRepository = equipmentRepository;
        this.departmentRepository = departmentRepository;
        this.workOrderRepository = workOrderRepository;
    }

    @Transactional(readOnly = true)
    public List<CostAllocationDto.EquipmentCostDto> getEquipmentCosts(
            Long institutionId, Long departmentId, LocalDate start, LocalDate end) {
        LocalDateTime startDt = start != null ? start.atStartOfDay() : null;
        LocalDateTime endDt = end != null ? end.plusDays(1).atStartOfDay() : null;

        List<Equipment> equipmentList = equipmentRepository.findAll().stream()
                .filter(e -> institutionId == null || Objects.equals(institutionId, e.getInstitutionId()))
                .filter(e -> departmentId == null || Objects.equals(departmentId, e.getDepartmentId()))
                .toList();

        Map<Long, String> deptNames = new HashMap<>();
        for (Department d : departmentRepository.findAll()) deptNames.put(d.getId(), d.getName());

        List<UsageCharge> charges = (institutionId != null
                ? chargeRepository.findByEquipmentInstitutionIdOrderByUsageDateDesc(institutionId)
                : chargeRepository.findAll()).stream()
                .filter(c -> startDt == null || !c.getUsageDate().isBefore(startDt))
                .filter(c -> endDt == null || c.getUsageDate().isBefore(endDt))
                .toList();

        List<WorkOrder> workOrders = (institutionId != null
                ? workOrderRepository.findByInstitutionIdOrderByCreatedAtDesc(institutionId)
                : workOrderRepository.findAll()).stream()
                .filter(w -> "COMPLETED".equalsIgnoreCase(w.getStatus()) && w.getCost() != null)
                .filter(w -> {
                    LocalDateTime ref = w.getDowntimeEnd() != null ? w.getDowntimeEnd() : w.getUpdatedAt();
                    if (ref == null) return true;
                    return (startDt == null || !ref.isBefore(startDt)) && (endDt == null || ref.isBefore(endDt));
                })
                .toList();

        Map<Long, List<UsageCharge>> chargesByEq = new HashMap<>();
        for (UsageCharge c : charges) {
            chargesByEq.computeIfAbsent(c.getEquipmentId(), k -> new ArrayList<>()).add(c);
        }

        Map<Long, BigDecimal> maintByEq = new HashMap<>();
        for (WorkOrder w : workOrders) {
            maintByEq.merge(w.getEquipmentId(), w.getCost(), BigDecimal::add);
        }

        List<CostAllocationDto.EquipmentCostDto> result = new ArrayList<>();
        for (Equipment eq : equipmentList) {
            List<UsageCharge> eqCharges = chargesByEq.getOrDefault(eq.getId(), Collections.emptyList());
            long totalMins = eqCharges.stream().mapToLong(c -> c.getActualMinutes() != null ? c.getActualMinutes() : 0L).sum();
            BigDecimal internal = sumByType(eqCharges, "INTERNAL");
            BigDecimal external = sumByType(eqCharges, "EXTERNAL");
            BigDecimal unassigned = sumByType(eqCharges, "UNASSIGNED");
            BigDecimal totalUsage = internal.add(external).add(unassigned).setScale(2, RoundingMode.HALF_UP);
            BigDecimal maintCost = maintByEq.getOrDefault(eq.getId(), BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

            result.add(CostAllocationDto.EquipmentCostDto.builder()
                    .equipmentId(eq.getId())
                    .equipmentName(eq.getName())
                    .assetTag(eq.getAssetTag())
                    .departmentId(eq.getDepartmentId())
                    .departmentName(eq.getDepartmentId() != null ? deptNames.getOrDefault(eq.getDepartmentId(), "Department #" + eq.getDepartmentId()) : "General")
                    .usageHours(Math.round((totalMins / 60.0) * 100.0) / 100.0)
                    .internalCost(internal)
                    .externalCost(external)
                    .unassignedCost(unassigned)
                    .totalUsageCost(totalUsage)
                    .maintenanceCost(maintCost)
                    .build());
        }
        result.sort(Comparator.comparing(CostAllocationDto.EquipmentCostDto::getTotalUsageCost).reversed());
        return result;
    }

    @Transactional(readOnly = true)
    public CostAllocationDto.DepartmentAllocationResponseDto getDepartmentAllocation(
            Long institutionId, Long departmentIdFilter, LocalDate start, LocalDate end) {
        LocalDateTime startDt = start != null ? start.atStartOfDay() : null;
        LocalDateTime endDt = end != null ? end.plusDays(1).atStartOfDay() : null;

        List<UsageCharge> charges = (institutionId != null
                ? chargeRepository.findByEquipmentInstitutionIdOrderByUsageDateDesc(institutionId)
                : chargeRepository.findAll()).stream()
                .filter(c -> departmentIdFilter == null || Objects.equals(departmentIdFilter, c.getDepartmentId()))
                .filter(c -> startDt == null || !c.getUsageDate().isBefore(startDt))
                .filter(c -> endDt == null || c.getUsageDate().isBefore(endDt))
                .toList();

        Map<Long, String> deptNames = new HashMap<>();
        for (Department d : departmentRepository.findAll()) deptNames.put(d.getId(), d.getName());

        Map<Long, BigDecimal> internalMap = new HashMap<>();
        Map<Long, BigDecimal> externalMap = new HashMap<>();
        BigDecimal unallocated = BigDecimal.ZERO;

        for (UsageCharge c : charges) {
            if (c.getDepartmentId() == null) {
                unallocated = unallocated.add(c.getAmount());
            } else if ("INTERNAL".equalsIgnoreCase(c.getChargeType())) {
                internalMap.merge(c.getDepartmentId(), c.getAmount(), BigDecimal::add);
            } else if ("EXTERNAL".equalsIgnoreCase(c.getChargeType())) {
                externalMap.merge(c.getDepartmentId(), c.getAmount(), BigDecimal::add);
            }
        }

        Set<Long> deptIds = new TreeSet<>();
        deptIds.addAll(internalMap.keySet());
        deptIds.addAll(externalMap.keySet());

        BigDecimal deptTotal = BigDecimal.ZERO;
        for (Long id : deptIds) {
            deptTotal = deptTotal.add(internalMap.getOrDefault(id, BigDecimal.ZERO))
                    .add(externalMap.getOrDefault(id, BigDecimal.ZERO));
        }
        BigDecimal grandTotal = deptTotal.add(unallocated).setScale(2, RoundingMode.HALF_UP);

        List<CostAllocationDto.DepartmentAllocationItemDto> items = new ArrayList<>();
        for (Long id : deptIds) {
            BigDecimal internal = internalMap.getOrDefault(id, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal external = externalMap.getOrDefault(id, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal total = internal.add(external).setScale(2, RoundingMode.HALF_UP);
            double pct = grandTotal.compareTo(BigDecimal.ZERO) > 0
                    ? total.multiply(BigDecimal.valueOf(100)).divide(grandTotal, 2, RoundingMode.HALF_UP).doubleValue()
                    : 0.0;
            items.add(CostAllocationDto.DepartmentAllocationItemDto.builder()
                    .departmentId(id)
                    .departmentName(deptNames.getOrDefault(id, "Department #" + id))
                    .internalCost(internal)
                    .externalCost(external)
                    .totalCost(total)
                    .percentageShare(pct)
                    .build());
        }
        items.sort(Comparator.comparing(CostAllocationDto.DepartmentAllocationItemDto::getTotalCost).reversed());

        return CostAllocationDto.DepartmentAllocationResponseDto.builder()
                .items(items)
                .unallocatedCost(unallocated.setScale(2, RoundingMode.HALF_UP))
                .grandTotalCost(grandTotal)
                .build();
    }

    private BigDecimal sumByType(List<UsageCharge> charges, String type) {
        return charges.stream()
                .filter(c -> type.equalsIgnoreCase(c.getChargeType()))
                .map(UsageCharge::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
