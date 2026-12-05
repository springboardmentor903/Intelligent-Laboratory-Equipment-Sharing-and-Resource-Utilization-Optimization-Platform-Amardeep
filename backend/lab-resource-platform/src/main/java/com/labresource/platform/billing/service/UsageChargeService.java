package com.labresource.platform.billing.service;

import com.labresource.platform.billing.dto.UsageChargeDto;
import com.labresource.platform.billing.entity.UsageCharge;
import com.labresource.platform.billing.repository.UsageChargeRepository;
import com.labresource.platform.booking.entity.Booking;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.institution.entity.Department;
import com.labresource.platform.institution.entity.Institution;
import com.labresource.platform.institution.repository.DepartmentRepository;
import com.labresource.platform.institution.repository.InstitutionRepository;
import com.labresource.platform.sharing.entity.SharingAgreement;
import com.labresource.platform.sharing.repository.SharingAgreementRepository;
import com.labresource.platform.sharing.service.SharingFeeService;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import com.labresource.platform.utilization.entity.Utilization;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class UsageChargeService {

    private final UsageChargeRepository chargeRepository;
    private final EquipmentRepository equipmentRepository;
    private final UserRepository userRepository;
    private final DepartmentRepository departmentRepository;
    private final InstitutionRepository institutionRepository;
    private final SharingAgreementRepository sharingAgreementRepository;
    private final SharingFeeService sharingFeeService;
    private final BigDecimal defaultInternalHourlyRate;

    public UsageChargeService(
            UsageChargeRepository chargeRepository,
            EquipmentRepository equipmentRepository,
            UserRepository userRepository,
            DepartmentRepository departmentRepository,
            InstitutionRepository institutionRepository,
            SharingAgreementRepository sharingAgreementRepository,
            SharingFeeService sharingFeeService,
            @Value("${app.billing.default-internal-hourly-rate:25.00}") BigDecimal defaultInternalHourlyRate) {
        this.chargeRepository = chargeRepository;
        this.equipmentRepository = equipmentRepository;
        this.userRepository = userRepository;
        this.departmentRepository = departmentRepository;
        this.institutionRepository = institutionRepository;
        this.sharingAgreementRepository = sharingAgreementRepository;
        this.sharingFeeService = sharingFeeService;
        this.defaultInternalHourlyRate = defaultInternalHourlyRate != null
                ? defaultInternalHourlyRate.setScale(2, RoundingMode.HALF_UP)
                : new BigDecimal("25.00");
    }

    @Transactional
    public Optional<UsageCharge> createChargeForCompletedBooking(Booking booking, Utilization usage, Equipment equipment) {
        if (booking == null || !"COMPLETED".equalsIgnoreCase(booking.getStatus()) || usage == null) {
            return Optional.empty();
        }
        if (chargeRepository.existsByBookingId(booking.getId())) {
            return chargeRepository.findByBookingId(booking.getId());
        }
        if (usage.getStartTime() == null || usage.getEndTime() == null || !usage.getEndTime().isAfter(usage.getStartTime())) {
            return Optional.empty();
        }

        long actualMinutes = Duration.between(usage.getStartTime(), usage.getEndTime()).toMinutes();
        if (actualMinutes <= 0) {
            return Optional.empty();
        }

        User user = userRepository.findById(booking.getUserId()).orElse(null);
        Long userInstId = user != null ? user.getInstitutionId() : null;
        Long deptId = user != null ? user.getDepartmentId() : null;
        Long eqInstId = equipment != null ? equipment.getInstitutionId() : null;

        String chargeType;
        if (userInstId == null) {
            chargeType = "UNASSIGNED";
        } else if (Objects.equals(userInstId, eqInstId)) {
            chargeType = "INTERNAL";
        } else {
            chargeType = "EXTERNAL";
        }

        BigDecimal hourlyRate = resolveHourlyRateSnapshot(booking, equipment, chargeType);
        long bookedMinutes = (booking.getStartTime() != null && booking.getEndTime() != null)
                ? Math.max(1L, Duration.between(booking.getStartTime(), booking.getEndTime()).toMinutes())
                : actualMinutes;

        BigDecimal amount = sharingFeeService.calculateActualFee(bookedMinutes, actualMinutes, hourlyRate);

        UsageCharge charge = new UsageCharge();
        charge.setBookingId(booking.getId());
        charge.setEquipmentId(booking.getEquipmentId());
        charge.setEquipmentInstitutionId(eqInstId);
        charge.setUserId(booking.getUserId());
        charge.setUserInstitutionId(userInstId);
        charge.setDepartmentId(deptId);
        charge.setChargeType(chargeType);
        charge.setActualMinutes(actualMinutes);
        charge.setHourlyRateSnapshot(hourlyRate);
        charge.setAmount(amount);
        charge.setStatus("UNASSIGNED".equals(chargeType) ? "UNBILLED" : "PENDING");
        charge.setUsageDate(usage.getEndTime());
        charge.setCreatedAt(LocalDateTime.now());

        booking.setActualFee(amount);
        return Optional.of(chargeRepository.save(charge));
    }

    private BigDecimal resolveHourlyRateSnapshot(Booking booking, Equipment equipment, String chargeType) {
        if (booking.getFeePerHour() != null && booking.getFeePerHour().compareTo(BigDecimal.ZERO) > 0) {
            return booking.getFeePerHour().setScale(2, RoundingMode.HALF_UP);
        }
        if ("EXTERNAL".equals(chargeType) && booking.getSharingAgreementId() != null) {
            BigDecimal agreementFee = sharingAgreementRepository.findById(booking.getSharingAgreementId())
                    .map(SharingAgreement::getFeePerHour)
                    .orElse(null);
            if (agreementFee != null) {
                return agreementFee.setScale(2, RoundingMode.HALF_UP);
            }
        }
        if (equipment != null && equipment.getHourlyCost() != null && equipment.getHourlyCost().compareTo(BigDecimal.ZERO) > 0) {
            return equipment.getHourlyCost().setScale(2, RoundingMode.HALF_UP);
        }
        if (equipment != null && equipment.getSpecifications() != null) {
            Object specRate = equipment.getSpecifications().get("hourlyRate");
            if (specRate != null) {
                try {
                    return new BigDecimal(specRate.toString()).setScale(2, RoundingMode.HALF_UP);
                } catch (NumberFormatException ignored) {
                    // fall back to default
                }
            }
        }
        return defaultInternalHourlyRate;
    }

    @Transactional(readOnly = true)
    public UsageChargeDto.PageResponse getMyCharges(Long userId, LocalDate start, LocalDate end, int page, int size) {
        List<UsageCharge> raw = chargeRepository.findByUserIdOrderByUsageDateDesc(userId);
        return filterAndPaginate(raw, null, null, null, start, end, page, size);
    }

    @Transactional(readOnly = true)
    public UsageChargeDto.PageResponse getInstitutionalCharges(
            Long institutionId, Long departmentId, String chargeType, String status,
            LocalDate start, LocalDate end, int page, int size) {
        List<UsageCharge> raw = chargeRepository.findByEquipmentInstitutionIdOrderByUsageDateDesc(institutionId);
        return filterAndPaginate(raw, departmentId, chargeType, status, start, end, page, size);
    }

    public UsageChargeDto.PageResponse filterAndPaginate(
            List<UsageCharge> raw,
            Long departmentId,
            String chargeType,
            String status,
            LocalDate start,
            LocalDate end,
            int page,
            int size) {
        LocalDateTime startDt = start != null ? start.atStartOfDay() : null;
        LocalDateTime endDt = end != null ? end.plusDays(1).atStartOfDay() : null;

        List<UsageCharge> filtered = raw.stream()
                .filter(c -> departmentId == null || Objects.equals(departmentId, c.getDepartmentId()))
                .filter(c -> chargeType == null || chargeType.isBlank() || chargeType.equalsIgnoreCase(c.getChargeType()))
                .filter(c -> status == null || status.isBlank() || status.equalsIgnoreCase(c.getStatus()))
                .filter(c -> startDt == null || !c.getUsageDate().isBefore(startDt))
                .filter(c -> endDt == null || c.getUsageDate().isBefore(endDt))
                .toList();

        BigDecimal totalAmount = filtered.stream()
                .map(UsageCharge::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        long totalMinutes = filtered.stream().mapToLong(c -> c.getActualMinutes() != null ? c.getActualMinutes() : 0L).sum();

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, size);
        int totalElements = filtered.size();
        int totalPages = totalElements == 0 ? 1 : (int) Math.ceil((double) totalElements / safeSize);
        int fromIdx = safePage * safeSize;
        List<UsageCharge> pageItems = fromIdx >= totalElements
                ? Collections.emptyList()
                : filtered.subList(fromIdx, Math.min(fromIdx + safeSize, totalElements));

        List<UsageChargeDto> dtos = toDtos(pageItems);

        return UsageChargeDto.PageResponse.builder()
                .content(dtos)
                .page(safePage)
                .size(safeSize)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .totalAmount(totalAmount)
                .totalMinutes(totalMinutes)
                .build();
    }

    public List<UsageChargeDto> toDtos(List<UsageCharge> charges) {
        Map<Long, Equipment> eqMap = new HashMap<>();
        for (Equipment e : equipmentRepository.findAll()) eqMap.put(e.getId(), e);
        Map<Long, Department> deptMap = new HashMap<>();
        for (Department d : departmentRepository.findAll()) deptMap.put(d.getId(), d);
        Map<Long, Institution> instMap = new HashMap<>();
        for (Institution i : institutionRepository.findAll()) instMap.put(i.getId(), i);

        return charges.stream().map(c -> {
            Equipment eq = eqMap.get(c.getEquipmentId());
            User u = userRepository.findById(c.getUserId()).orElse(null);
            Department dept = c.getDepartmentId() != null ? deptMap.get(c.getDepartmentId()) : null;
            Institution userInst = c.getUserInstitutionId() != null ? instMap.get(c.getUserInstitutionId()) : null;

            return UsageChargeDto.builder()
                    .id(c.getId())
                    .bookingId(c.getBookingId())
                    .equipmentId(c.getEquipmentId())
                    .equipmentName(eq != null ? eq.getName() : "Equipment #" + c.getEquipmentId())
                    .assetTag(eq != null ? eq.getAssetTag() : null)
                    .equipmentInstitutionId(c.getEquipmentInstitutionId())
                    .userId(c.getUserId())
                    .userName(u != null ? ((u.getFullName() != null && !u.getFullName().isBlank()) ? u.getFullName() : u.getEmail()) : "User #" + c.getUserId())
                    .userInstitutionId(c.getUserInstitutionId())
                    .userInstitutionName(userInst != null ? userInst.getName() : null)
                    .departmentId(c.getDepartmentId())
                    .departmentName(dept != null ? dept.getName() : (c.getDepartmentId() != null ? "Department #" + c.getDepartmentId() : "Unallocated"))
                    .chargeType(c.getChargeType())
                    .actualMinutes(c.getActualMinutes())
                    .hourlyRateSnapshot(c.getHourlyRateSnapshot())
                    .amount(c.getAmount())
                    .status(c.getStatus())
                    .invoiceId(c.getInvoiceId())
                    .usageDate(c.getUsageDate())
                    .createdAt(c.getCreatedAt())
                    .build();
        }).toList();
    }
}
