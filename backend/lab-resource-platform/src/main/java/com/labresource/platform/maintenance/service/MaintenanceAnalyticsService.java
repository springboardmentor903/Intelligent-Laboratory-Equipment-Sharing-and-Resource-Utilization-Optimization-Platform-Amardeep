package com.labresource.platform.maintenance.service;

import com.labresource.platform.analytics.service.UtilizationAnalyticsService;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.maintenance.dto.DowntimeSummaryDto;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.repository.WorkOrderRepository;
import com.labresource.platform.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class MaintenanceAnalyticsService {

    private final WorkOrderRepository workOrderRepository;
    private final EquipmentRepository equipmentRepository;
    private final UserRepository userRepository;
    private final UtilizationAnalyticsService utilizationAnalyticsService;

    public MaintenanceAnalyticsService(
            WorkOrderRepository workOrderRepository,
            EquipmentRepository equipmentRepository,
            UserRepository userRepository,
            UtilizationAnalyticsService utilizationAnalyticsService) {
        this.workOrderRepository = workOrderRepository;
        this.equipmentRepository = equipmentRepository;
        this.userRepository = userRepository;
        this.utilizationAnalyticsService = utilizationAnalyticsService;
    }

    public List<DowntimeSummaryDto.EquipmentMaintenanceHistoryDto> getEquipmentHistory(Long equipmentId, int page, int size) {
        List<WorkOrder> completed = workOrderRepository.findByEquipmentIdAndStatusOrderByDowntimeEndDesc(equipmentId, "COMPLETED");
        int fromIdx = Math.max(0, page) * Math.max(1, size);
        if (fromIdx >= completed.size()) return Collections.emptyList();
        int toIdx = Math.min(fromIdx + Math.max(1, size), completed.size());

        return completed.subList(fromIdx, toIdx).stream().map(wo ->
                DowntimeSummaryDto.EquipmentMaintenanceHistoryDto.builder()
                        .workOrderId(wo.getId())
                        .workOrderNumber(wo.getWorkOrderNumber())
                        .type(wo.getType())
                        .title(wo.getTitle())
                        .priority(wo.getPriority())
                        .assignedTechnicianId(wo.getAssignedTechnicianId())
                        .assignedTechnicianName(wo.getAssignedTechnicianId() != null ? userName(wo.getAssignedTechnicianId()) : null)
                        .downtimeStart(wo.getDowntimeStart() != null ? wo.getDowntimeStart().toString() : null)
                        .downtimeEnd(wo.getDowntimeEnd() != null ? wo.getDowntimeEnd().toString() : null)
                        .downtimeMinutes(wo.getDowntimeMinutes() != null ? wo.getDowntimeMinutes() : 0L)
                        .cost(wo.getCost())
                        .resolutionNotes(wo.getResolutionNotes())
                        .build()
        ).toList();
    }

    public DowntimeSummaryDto getDowntimeSummary(
            String scope, Long scopeId, Long institutionId, LocalDateTime start, LocalDateTime end) {
        LocalDateTime resolvedStart = start != null ? start : LocalDateTime.now().minusDays(30);
        LocalDateTime resolvedEnd = end != null ? end : LocalDateTime.now();
        String normalizedScope = scope != null ? scope.toUpperCase() : "INSTITUTION";

        List<Equipment> scopedEquipment = equipmentRepository.findAll().stream()
                .filter(eq -> institutionId == null || institutionId.equals(eq.getInstitutionId()))
                .filter(eq -> switch (normalizedScope) {
                    case "EQUIPMENT" -> scopeId != null && scopeId.equals(eq.getId());
                    case "DEPARTMENT" -> scopeId != null && scopeId.equals(eq.getDepartmentId());
                    default -> true;
                })
                .toList();

        List<WorkOrder> institutionWorkOrders = workOrderRepository.findByInstitutionIdOrderByCreatedAtDesc(institutionId);
        Map<Long, List<WorkOrder>> workOrdersByEquipment = new HashMap<>();
        for (WorkOrder wo : institutionWorkOrders) {
            if (wo.getDowntimeStart() == null) continue;
            LocalDateTime woEnd = wo.getDowntimeEnd() != null ? wo.getDowntimeEnd() : LocalDateTime.now();
            if (wo.getDowntimeStart().isBefore(resolvedEnd) && woEnd.isAfter(resolvedStart)) {
                workOrdersByEquipment.computeIfAbsent(wo.getEquipmentId(), k -> new ArrayList<>()).add(wo);
            }
        }

        long totalRaw = 0L;
        long totalOpenHours = 0L;
        long totalWos = 0L;
        long totalAvailable = 0L;
        List<DowntimeSummaryDto.EquipmentDowntimeDto> breakdown = new ArrayList<>();

        for (Equipment eq : scopedEquipment) {
            long availMins = utilizationAnalyticsService.calculateAvailableMinutes(eq, resolvedStart, resolvedEnd);
            totalAvailable += availMins;

            List<WorkOrder> eqWos = workOrdersByEquipment.getOrDefault(eq.getId(), Collections.emptyList());
            long eqRaw = 0L;
            long eqOpen = 0L;
            for (WorkOrder wo : eqWos) {
                LocalDateTime woEnd = wo.getDowntimeEnd() != null ? wo.getDowntimeEnd() : LocalDateTime.now();
                LocalDateTime overlapStart = wo.getDowntimeStart().isAfter(resolvedStart) ? wo.getDowntimeStart() : resolvedStart;
                LocalDateTime overlapEnd = woEnd.isBefore(resolvedEnd) ? woEnd : resolvedEnd;
                if (overlapEnd.isAfter(overlapStart)) {
                    eqRaw += Duration.between(overlapStart, overlapEnd).toMinutes();
                    eqOpen += calculateOpenHoursOverlap(eq, overlapStart, overlapEnd);
                }
            }

            totalRaw += eqRaw;
            totalOpenHours += eqOpen;
            totalWos += eqWos.size();

            if (!eqWos.isEmpty() || "EQUIPMENT".equals(normalizedScope)) {
                double lostPct = availMins > 0 ? Math.min(100.0, Math.round((eqOpen * 1000.0) / availMins) / 10.0) : 0.0;
                breakdown.add(DowntimeSummaryDto.EquipmentDowntimeDto.builder()
                        .equipmentId(eq.getId())
                        .equipmentName(eq.getName())
                        .assetTag(eq.getAssetTag())
                        .rawDowntimeMinutes(eqRaw)
                        .openHoursDowntimeMinutes(eqOpen)
                        .workOrderCount((long) eqWos.size())
                        .availableMinutes(availMins)
                        .openHoursLostPercent(lostPct)
                        .build());
            }
        }

        breakdown.sort(Comparator.comparingLong(DowntimeSummaryDto.EquipmentDowntimeDto::getRawDowntimeMinutes).reversed());
        double avgDowntime = totalWos > 0 ? Math.round((totalRaw * 10.0) / totalWos) / 10.0 : 0.0;
        double totalLostPct = totalAvailable > 0 ? Math.min(100.0, Math.round((totalOpenHours * 1000.0) / totalAvailable) / 10.0) : 0.0;

        return DowntimeSummaryDto.builder()
                .scope(normalizedScope)
                .totalRawDowntimeMinutes(totalRaw)
                .totalOpenHoursDowntimeMinutes(totalOpenHours)
                .workOrderCount(totalWos)
                .averageDowntimeMinutes(avgDowntime)
                .totalAvailableMinutes(totalAvailable)
                .openHoursLostPercent(totalLostPct)
                .equipmentBreakdown(breakdown)
                .build();
    }

    private long calculateOpenHoursOverlap(Equipment eq, LocalDateTime start, LocalDateTime end) {
        Map<Integer, UtilizationAnalyticsService.DailySchedule> schedule = utilizationAnalyticsService.resolveSchedule(eq);
        long openMinutes = 0L;
        LocalDate dStart = start.toLocalDate();
        LocalDate dEnd = end.toLocalDate();
        for (LocalDate date = dStart; !date.isAfter(dEnd); date = date.plusDays(1)) {
            UtilizationAnalyticsService.DailySchedule ds = schedule.get(date.getDayOfWeek().getValue());
            if (ds == null || !ds.isOpen()) continue;
            LocalDateTime opStart = date.atTime(ds.openTime());
            LocalDateTime opEnd = date.atTime(ds.closeTime());
            LocalDateTime s = start.isAfter(opStart) ? start : opStart;
            LocalDateTime e = end.isBefore(opEnd) ? end : opEnd;
            if (e.isAfter(s)) {
                openMinutes += Duration.between(s, e).toMinutes();
            }
        }
        return openMinutes;
    }

    private String userName(Long userId) {
        return userRepository.findById(userId)
                .map(u -> (u.getFullName() != null && !u.getFullName().isBlank()) ? u.getFullName() : u.getEmail())
                .orElse("User #" + userId);
    }
}

