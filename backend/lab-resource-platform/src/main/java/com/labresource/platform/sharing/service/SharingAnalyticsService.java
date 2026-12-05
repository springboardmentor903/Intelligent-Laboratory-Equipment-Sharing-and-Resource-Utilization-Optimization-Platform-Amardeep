package com.labresource.platform.sharing.service;

import com.labresource.platform.booking.entity.Booking;
import com.labresource.platform.booking.repository.BookingRepository;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.institution.entity.Institution;
import com.labresource.platform.institution.repository.InstitutionRepository;
import com.labresource.platform.sharing.dto.*;
import com.labresource.platform.sharing.entity.SharingAgreement;
import com.labresource.platform.sharing.repository.SharingAgreementRepository;
import com.labresource.platform.utilization.entity.Utilization;
import com.labresource.platform.utilization.repository.UtilizationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.IsoFields;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class SharingAnalyticsService {

    private final UtilizationRepository utilizationRepository;
    private final BookingRepository bookingRepository;
    private final SharingAgreementRepository agreementRepository;
    private final EquipmentRepository equipmentRepository;
    private final InstitutionRepository institutionRepository;

    public SharingAnalyticsService(
            UtilizationRepository utilizationRepository,
            BookingRepository bookingRepository,
            SharingAgreementRepository agreementRepository,
            EquipmentRepository equipmentRepository,
            InstitutionRepository institutionRepository) {
        this.utilizationRepository = utilizationRepository;
        this.bookingRepository = bookingRepository;
        this.agreementRepository = agreementRepository;
        this.equipmentRepository = equipmentRepository;
        this.institutionRepository = institutionRepository;
    }

    private String institutionName(Long id) {
        if (id == null) return "Unknown";
        return institutionRepository.findById(id).map(Institution::getName).orElse("Institution #" + id);
    }

    private String equipmentName(Long id) {
        if (id == null) return "Unknown";
        return equipmentRepository.findById(id).map(Equipment::getName).orElse("Equipment #" + id);
    }

    // ---- Analytics Summary ----
    public SharingAnalyticsSummaryDto getSummary(Long institutionId, LocalDateTime start, LocalDateTime end) {
        LocalDateTime resolvedStart = start != null ? start : LocalDateTime.now().minusDays(30);
        LocalDateTime resolvedEnd = end != null ? end : LocalDateTime.now();

        // Get all agreements where this institution is owner or partner (or all if institutionId == null)
        List<SharingAgreement> allAgreements = agreementRepository.findAll();
        List<SharingAgreement> ownerAgreements = institutionId == null
                ? allAgreements
                : agreementRepository.findByOwnerInstitutionIdOrderByCreatedAtDesc(institutionId);
        List<SharingAgreement> partnerAgreements = institutionId == null
                ? Collections.emptyList()
                : agreementRepository.findByPartnerInstitutionIdOrderByCreatedAtDesc(institutionId);

        long activeOwner = ownerAgreements.stream().filter(a -> "ACTIVE".equalsIgnoreCase(a.getStatus())).count();
        long activePartner = partnerAgreements.stream().filter(a -> "ACTIVE".equalsIgnoreCase(a.getStatus())).count();
        long activeAgreements = activeOwner + activePartner;

        Set<Long> partnerIds = new HashSet<>();
        ownerAgreements.stream().filter(a -> "ACTIVE".equalsIgnoreCase(a.getStatus())).forEach(a -> partnerIds.add(a.getPartnerInstitutionId()));
        partnerAgreements.stream().filter(a -> "ACTIVE".equalsIgnoreCase(a.getStatus())).forEach(a -> partnerIds.add(a.getOwnerInstitutionId()));
        long partnerCount = partnerIds.size();

        LocalDate now = LocalDate.now();
        LocalDate in30 = now.plusDays(30);
        long expiringSoon = ownerAgreements.stream()
                .filter(a -> "ACTIVE".equalsIgnoreCase(a.getStatus()))
                .filter(a -> a.getAgreementEndDate() != null && !a.getAgreementEndDate().isBefore(now) && !a.getAgreementEndDate().isAfter(in30))
                .count()
                + partnerAgreements.stream()
                .filter(a -> "ACTIVE".equalsIgnoreCase(a.getStatus()))
                .filter(a -> a.getAgreementEndDate() != null && !a.getAgreementEndDate().isBefore(now) && !a.getAgreementEndDate().isAfter(in30))
                .count();

        // Utilization records: "SHARED" type for equipment owned by this institution = hours provided
        List<Utilization> allSharedUtils = utilizationRepository.findAll().stream()
                .filter(u -> "SHARED".equalsIgnoreCase(u.getUsageType()))
                .filter(u -> {
                    if (u.getStartTime() == null) return false;
                    return !u.getStartTime().isBefore(resolvedStart) && !u.getStartTime().isAfter(resolvedEnd);
                })
                .toList();

        // Equipment owned by this institution (all equipment if institutionId == null)
        Set<Long> ownedEquipmentIds = equipmentRepository.findAll().stream()
                .filter(e -> institutionId == null || institutionId.equals(e.getInstitutionId()))
                .map(Equipment::getId)
                .collect(Collectors.toSet());

        // Map agreement id -> agreement for scoped filtering
        Map<Long, SharingAgreement> relevantAgreements = new HashMap<>();
        ownerAgreements.forEach(a -> relevantAgreements.put(a.getId(), a));
        partnerAgreements.forEach(a -> relevantAgreements.put(a.getId(), a));
        Set<Long> partnerAgreementIds = partnerAgreements.stream().map(SharingAgreement::getId).collect(Collectors.toSet());

        // Hours provided = shared utilization on equipment owned by this institution
        double minutesProvided = allSharedUtils.stream()
                .filter(u -> ownedEquipmentIds.contains(u.getEquipmentId()))
                .mapToDouble(u -> {
                    if (u.getStartTime() == null) return 0;
                    LocalDateTime endT = u.getEndTime() != null ? u.getEndTime() : LocalDateTime.now();
                    return Duration.between(u.getStartTime(), endT).toMinutes();
                }).sum();

        // Hours used = shared utilization by users of this institution on external equipment
        double minutesUsed = allSharedUtils.stream()
                .filter(u -> institutionId == null || !ownedEquipmentIds.contains(u.getEquipmentId()))
                .filter(u -> {
                    if (u.getBookingId() == null) return false;
                    return bookingRepository.findById(u.getBookingId())
                            .map(b -> b.getSharingAgreementId() != null && (institutionId == null || partnerAgreementIds.contains(b.getSharingAgreementId())))
                            .orElse(false);
                })
                .mapToDouble(u -> {
                    if (u.getStartTime() == null) return 0;
                    LocalDateTime endT = u.getEndTime() != null ? u.getEndTime() : LocalDateTime.now();
                    return Duration.between(u.getStartTime(), endT).toMinutes();
                }).sum();

        // Fees from COMPLETED bookings
        List<Booking> sharedBookings = bookingRepository.findAll().stream()
                .filter(b -> b.getSharingAgreementId() != null)
                .filter(b -> institutionId == null || relevantAgreements.containsKey(b.getSharingAgreementId()))
                .filter(b -> {
                    if (b.getStartTime() == null) return false;
                    return !b.getStartTime().isBefore(resolvedStart) && !b.getStartTime().isAfter(resolvedEnd);
                })
                .toList();

        // Owner's bookings (equipment owned by this institution)
        List<Booking> providedBookings = sharedBookings.stream()
                .filter(b -> ownedEquipmentIds.contains(b.getEquipmentId()))
                .toList();

        // Bookings where this institution is the partner (equipment not owned by this institution)
        List<Booking> usedBookings = sharedBookings.stream()
                .filter(b -> institutionId == null || !ownedEquipmentIds.contains(b.getEquipmentId()))
                .toList();

        BigDecimal feesEarned = providedBookings.stream()
                .filter(b -> "COMPLETED".equalsIgnoreCase(b.getStatus()))
                .map(b -> b.getActualFee() != null ? b.getActualFee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal feesOwed = usedBookings.stream()
                .filter(b -> "COMPLETED".equalsIgnoreCase(b.getStatus()))
                .map(b -> b.getActualFee() != null ? b.getActualFee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal expectedFees = sharedBookings.stream()
                .filter(b -> List.of("PENDING", "PENDING_APPROVAL", "CONFIRMED").contains(b.getStatus() != null ? b.getStatus().toUpperCase() : ""))
                .map(b -> b.getEstimatedFee() != null ? b.getEstimatedFee() : BigDecimal.ZERO)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long bookingsUnderAgreements = sharedBookings.size();

        // No-show rate from shared bookings
        long noShows = sharedBookings.stream().filter(b -> "NO_SHOW".equalsIgnoreCase(b.getStatus())).count();
        long completed = sharedBookings.stream().filter(b -> List.of("COMPLETED", "IN_USE", "NO_SHOW").contains(b.getStatus() != null ? b.getStatus().toUpperCase() : "")).count();
        double noShowRate = completed > 0 ? Math.round((noShows * 100.0 / completed) * 10.0) / 10.0 : 0.0;

        // External share percent: external usage / total equipment usage by this institution
        List<Utilization> allOwnedUtils = utilizationRepository.findAll().stream()
                .filter(u -> ownedEquipmentIds.contains(u.getEquipmentId()))
                .filter(u -> u.getStartTime() != null && !u.getStartTime().isBefore(resolvedStart) && !u.getStartTime().isAfter(resolvedEnd))
                .toList();
        double totalOwnedMinutes = allOwnedUtils.stream().mapToDouble(u -> {
            LocalDateTime endT = u.getEndTime() != null ? u.getEndTime() : LocalDateTime.now();
            return Duration.between(u.getStartTime(), endT).toMinutes();
        }).sum();
        double externalShare = totalOwnedMinutes > 0 ? Math.round((minutesProvided / totalOwnedMinutes) * 1000.0) / 10.0 : 0.0;

        return SharingAnalyticsSummaryDto.builder()
                .institutionId(institutionId)
                .institutionName(institutionId != null ? institutionName(institutionId) : "All Institutions")
                .hoursProvided(Math.round(minutesProvided / 60.0 * 100.0) / 100.0)
                .hoursUsed(Math.round(minutesUsed / 60.0 * 100.0) / 100.0)
                .feesEarned(feesEarned.setScale(2, RoundingMode.HALF_UP))
                .feesOwed(feesOwed.setScale(2, RoundingMode.HALF_UP))
                .expectedFees(expectedFees.setScale(2, RoundingMode.HALF_UP))
                .bookingsUnderAgreements(bookingsUnderAgreements)
                .noShowRate(noShowRate)
                .activeAgreements(activeAgreements)
                .partnerCount(partnerCount)
                .agreementsExpiringSoon(expiringSoon)
                .externalSharePercent(Math.min(100.0, externalShare))
                .build();
    }

    // ---- Trends ----
    public List<SharingTrendDto> getTrends(Long institutionId, String groupBy, LocalDateTime start, LocalDateTime end) {
        LocalDateTime resolvedStart = start != null ? start : LocalDateTime.now().minusMonths(6);
        LocalDateTime resolvedEnd = end != null ? end : LocalDateTime.now();
        boolean weekly = "weekly".equalsIgnoreCase(groupBy);

        Set<Long> ownedEquipmentIds = equipmentRepository.findAll().stream()
                .filter(e -> institutionId == null || institutionId.equals(e.getInstitutionId()))
                .map(Equipment::getId)
                .collect(Collectors.toSet());

        Set<Long> relevantAgreementIds = institutionId == null
                ? null
                : agreementRepository.findAll().stream()
                        .filter(a -> institutionId.equals(a.getOwnerInstitutionId()) || institutionId.equals(a.getPartnerInstitutionId()))
                        .map(SharingAgreement::getId)
                        .collect(Collectors.toSet());

        List<Booking> sharedBookings = bookingRepository.findAll().stream()
                .filter(b -> b.getSharingAgreementId() != null && b.getStartTime() != null)
                .filter(b -> relevantAgreementIds == null || relevantAgreementIds.contains(b.getSharingAgreementId()))
                .filter(b -> !b.getStartTime().isBefore(resolvedStart) && !b.getStartTime().isAfter(resolvedEnd))
                .toList();

        // Build period keys
        Map<String, SharingTrendDto> trendMap = new LinkedHashMap<>();

        // Fill empty periods
        LocalDateTime cursor = resolvedStart;
        while (!cursor.isAfter(resolvedEnd)) {
            String key;
            String label;
            if (weekly) {
                int week = cursor.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
                int year = cursor.get(IsoFields.WEEK_BASED_YEAR);
                key = year + "-W" + String.format("%02d", week);
                label = "Week " + week + " " + year;
            } else {
                key = cursor.format(DateTimeFormatter.ofPattern("yyyy-MM"));
                label = cursor.format(DateTimeFormatter.ofPattern("MMM yyyy"));
            }
            trendMap.putIfAbsent(key, SharingTrendDto.builder()
                    .period(key).periodLabel(label)
                    .hoursProvided(0.0).hoursUsed(0.0)
                    .feesEarned(BigDecimal.ZERO).feesOwed(BigDecimal.ZERO)
                    .bookingsCount(0L).build());
            cursor = weekly ? cursor.plusWeeks(1) : cursor.plusMonths(1);
        }

        for (Booking b : sharedBookings) {
            String key;
            if (weekly) {
                int week = b.getStartTime().get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
                int year = b.getStartTime().get(IsoFields.WEEK_BASED_YEAR);
                key = year + "-W" + String.format("%02d", week);
            } else {
                key = b.getStartTime().format(DateTimeFormatter.ofPattern("yyyy-MM"));
            }

            SharingTrendDto dto = trendMap.get(key);
            if (dto == null) continue;

            boolean isProvided = ownedEquipmentIds.contains(b.getEquipmentId());
            long mins = b.getStartTime() != null && b.getEndTime() != null
                    ? Duration.between(b.getStartTime(), b.getEndTime()).toMinutes() : 0;
            double hours = mins / 60.0;

            if (isProvided) {
                dto.setHoursProvided(Math.round((dto.getHoursProvided() + hours) * 100.0) / 100.0);
                BigDecimal fee = "COMPLETED".equalsIgnoreCase(b.getStatus()) && b.getActualFee() != null
                        ? b.getActualFee()
                        : (("PENDING".equalsIgnoreCase(b.getStatus()) || "PENDING_APPROVAL".equalsIgnoreCase(b.getStatus()) || "CONFIRMED".equalsIgnoreCase(b.getStatus())) && b.getEstimatedFee() != null)
                        ? b.getEstimatedFee() : BigDecimal.ZERO;
                dto.setFeesEarned(dto.getFeesEarned().add(fee).setScale(2, RoundingMode.HALF_UP));
            } else {
                dto.setHoursUsed(Math.round((dto.getHoursUsed() + hours) * 100.0) / 100.0);
                BigDecimal fee = "COMPLETED".equalsIgnoreCase(b.getStatus()) && b.getActualFee() != null
                        ? b.getActualFee()
                        : (("PENDING".equalsIgnoreCase(b.getStatus()) || "PENDING_APPROVAL".equalsIgnoreCase(b.getStatus()) || "CONFIRMED".equalsIgnoreCase(b.getStatus())) && b.getEstimatedFee() != null)
                        ? b.getEstimatedFee() : BigDecimal.ZERO;
                dto.setFeesOwed(dto.getFeesOwed().add(fee).setScale(2, RoundingMode.HALF_UP));
            }
            dto.setBookingsCount(dto.getBookingsCount() + 1);
        }

        return new ArrayList<>(trendMap.values());
    }

    // ---- Partner Analytics ----
    public List<PartnerAnalyticsDto> getPartnerAnalytics(Long institutionId, LocalDateTime start, LocalDateTime end,
                                                         String sortBy, String sortDir, int page, int size) {
        if (institutionId == null) {
            return Collections.emptyList();
        }
        LocalDateTime resolvedStart = start != null ? start : LocalDateTime.now().minusMonths(6);
        LocalDateTime resolvedEnd = end != null ? end : LocalDateTime.now();

        Set<Long> ownedEquipmentIds = equipmentRepository.findAll().stream()
                .filter(e -> institutionId.equals(e.getInstitutionId()))
                .map(Equipment::getId)
                .collect(Collectors.toSet());

        List<SharingAgreement> ownerAgreements = agreementRepository.findByOwnerInstitutionIdOrderByCreatedAtDesc(institutionId);
        List<SharingAgreement> partnerAgreements = agreementRepository.findByPartnerInstitutionIdOrderByCreatedAtDesc(institutionId);

        Map<Long, PartnerAnalyticsDto> partnerMap = new LinkedHashMap<>();

        // Process bookings
        List<Booking> sharedBookings = bookingRepository.findAll().stream()
                .filter(b -> b.getSharingAgreementId() != null && b.getStartTime() != null)
                .filter(b -> !b.getStartTime().isBefore(resolvedStart) && !b.getStartTime().isAfter(resolvedEnd))
                .toList();

        // Map agreement id -> agreement
        Map<Long, SharingAgreement> agreementMap = new HashMap<>();
        ownerAgreements.forEach(a -> agreementMap.put(a.getId(), a));
        partnerAgreements.forEach(a -> agreementMap.put(a.getId(), a));

        for (Booking b : sharedBookings) {
            SharingAgreement ag = agreementMap.get(b.getSharingAgreementId());
            if (ag == null) continue;

            Long partnerId;
            boolean isProvided; // from institutionId's perspective
            if (institutionId.equals(ag.getOwnerInstitutionId())) {
                partnerId = ag.getPartnerInstitutionId();
                isProvided = true;
            } else if (institutionId.equals(ag.getPartnerInstitutionId())) {
                partnerId = ag.getOwnerInstitutionId();
                isProvided = false;
            } else continue;

            PartnerAnalyticsDto dto = partnerMap.computeIfAbsent(partnerId, pid -> PartnerAnalyticsDto.builder()
                    .partnerInstitutionId(pid)
                    .partnerInstitutionName(institutionName(pid))
                    .hoursProvided(0.0).hoursUsed(0.0)
                    .feesEarned(BigDecimal.ZERO).feesOwed(BigDecimal.ZERO)
                    .balance(BigDecimal.ZERO)
                    .agreementCount(0L).bookingCount(0L)
                    .build());

            long mins = b.getStartTime() != null && b.getEndTime() != null
                    ? Duration.between(b.getStartTime(), b.getEndTime()).toMinutes() : 0;
            double hours = mins / 60.0;
            BigDecimal fee = "COMPLETED".equalsIgnoreCase(b.getStatus()) && b.getActualFee() != null
                    ? b.getActualFee() : b.getEstimatedFee() != null ? b.getEstimatedFee() : BigDecimal.ZERO;

            if (isProvided) {
                dto.setHoursProvided(Math.round((dto.getHoursProvided() + hours) * 100.0) / 100.0);
                dto.setFeesEarned(dto.getFeesEarned().add(fee).setScale(2, RoundingMode.HALF_UP));
            } else {
                dto.setHoursUsed(Math.round((dto.getHoursUsed() + hours) * 100.0) / 100.0);
                dto.setFeesOwed(dto.getFeesOwed().add(fee).setScale(2, RoundingMode.HALF_UP));
            }
            dto.setBookingCount(dto.getBookingCount() + 1);
        }

        // Agreement counts
        Map<Long, Long> agreementCounts = new HashMap<>();
        for (SharingAgreement ag : ownerAgreements) {
            agreementCounts.merge(ag.getPartnerInstitutionId(), 1L, Long::sum);
        }
        for (SharingAgreement ag : partnerAgreements) {
            agreementCounts.merge(ag.getOwnerInstitutionId(), 1L, Long::sum);
        }

        partnerMap.forEach((pid, dto) -> {
            dto.setAgreementCount(agreementCounts.getOrDefault(pid, 0L));
            dto.setBalance(dto.getFeesEarned().subtract(dto.getFeesOwed()).setScale(2, RoundingMode.HALF_UP));
        });

        // Also add partners with no bookings but with agreements
        agreementCounts.forEach((pid, count) -> {
            if (!partnerMap.containsKey(pid)) {
                partnerMap.put(pid, PartnerAnalyticsDto.builder()
                        .partnerInstitutionId(pid)
                        .partnerInstitutionName(institutionName(pid))
                        .hoursProvided(0.0).hoursUsed(0.0)
                        .feesEarned(BigDecimal.ZERO).feesOwed(BigDecimal.ZERO)
                        .balance(BigDecimal.ZERO)
                        .agreementCount(count).bookingCount(0L)
                        .build());
            }
        });

        List<PartnerAnalyticsDto> result = new ArrayList<>(partnerMap.values());
        Comparator<PartnerAnalyticsDto> comparator = switch (sortBy != null ? sortBy : "totalFees") {
            case "partnerInstitutionName" -> Comparator.comparing(PartnerAnalyticsDto::getPartnerInstitutionName, String.CASE_INSENSITIVE_ORDER);
            case "hoursProvided" -> Comparator.comparingDouble(PartnerAnalyticsDto::getHoursProvided);
            case "hoursUsed" -> Comparator.comparingDouble(PartnerAnalyticsDto::getHoursUsed);
            case "feesEarned" -> Comparator.comparing(PartnerAnalyticsDto::getFeesEarned);
            case "feesOwed" -> Comparator.comparing(PartnerAnalyticsDto::getFeesOwed);
            case "balance" -> Comparator.comparing(PartnerAnalyticsDto::getBalance);
            case "agreementCount" -> Comparator.comparingLong(PartnerAnalyticsDto::getAgreementCount);
            case "bookingCount" -> Comparator.comparingLong(PartnerAnalyticsDto::getBookingCount);
            default -> Comparator.comparing(d -> d.getFeesEarned().add(d.getFeesOwed()));
        };
        if (!"asc".equalsIgnoreCase(sortDir)) {
            comparator = comparator.reversed();
        }
        result.sort(comparator);

        int fromIdx = page * size;
        int toIdx = Math.min(fromIdx + size, result.size());
        if (fromIdx >= result.size()) return Collections.emptyList();
        return result.subList(fromIdx, toIdx);
    }

    // ---- Partnership Report ----
    public PartnershipReportDto getPartnershipReport(Long institutionAId, Long institutionBId) {
        Set<Long> ownedByA = equipmentRepository.findAll().stream()
                .filter(e -> institutionAId.equals(e.getInstitutionId()))
                .map(Equipment::getId)
                .collect(Collectors.toSet());

        // All bookings for agreements between A and B
        List<SharingAgreement> agreements = new ArrayList<>();
        agreements.addAll(agreementRepository.findByOwnerInstitutionIdOrderByCreatedAtDesc(institutionAId).stream()
                .filter(a -> institutionBId.equals(a.getPartnerInstitutionId())).toList());
        agreements.addAll(agreementRepository.findByOwnerInstitutionIdOrderByCreatedAtDesc(institutionBId).stream()
                .filter(a -> institutionAId.equals(a.getPartnerInstitutionId())).toList());

        Set<Long> agreementIds = agreements.stream().map(SharingAgreement::getId).collect(Collectors.toSet());

        List<Booking> bookings = bookingRepository.findAll().stream()
                .filter(b -> b.getSharingAgreementId() != null && agreementIds.contains(b.getSharingAgreementId()))
                .toList();

        double hoursAtoB = 0, hoursBtoA = 0;
        BigDecimal feesAtoB = BigDecimal.ZERO, feesBtoA = BigDecimal.ZERO;
        long bookingCount = bookings.size();
        long noShows = 0;
        long attended = 0;

        for (Booking b : bookings) {
            long mins = b.getStartTime() != null && b.getEndTime() != null
                    ? Duration.between(b.getStartTime(), b.getEndTime()).toMinutes() : 0;
            double hours = mins / 60.0;
            BigDecimal fee = "COMPLETED".equalsIgnoreCase(b.getStatus()) && b.getActualFee() != null
                    ? b.getActualFee() : b.getEstimatedFee() != null ? b.getEstimatedFee() : BigDecimal.ZERO;

            boolean aOwns = ownedByA.contains(b.getEquipmentId());
            if (aOwns) { hoursAtoB += hours; feesAtoB = feesAtoB.add(fee); }
            else { hoursBtoA += hours; feesBtoA = feesBtoA.add(fee); }

            if ("NO_SHOW".equalsIgnoreCase(b.getStatus())) noShows++;
            if (List.of("COMPLETED", "IN_USE", "NO_SHOW").contains(b.getStatus() != null ? b.getStatus().toUpperCase() : "")) attended++;
        }

        double noShowRate = attended > 0 ? Math.round((noShows * 100.0 / attended) * 10.0) / 10.0 : 0.0;

        // Monthly trends
        Map<String, SharingTrendDto> monthlyMap = new LinkedHashMap<>();
        for (Booking b : bookings) {
            if (b.getStartTime() == null) continue;
            String key = b.getStartTime().format(DateTimeFormatter.ofPattern("yyyy-MM"));
            String label = b.getStartTime().format(DateTimeFormatter.ofPattern("MMM yyyy"));
            SharingTrendDto trend = monthlyMap.computeIfAbsent(key, k -> SharingTrendDto.builder()
                    .period(key).periodLabel(label)
                    .hoursProvided(0.0).hoursUsed(0.0)
                    .feesEarned(BigDecimal.ZERO).feesOwed(BigDecimal.ZERO)
                    .bookingsCount(0L).build());
            long mins = b.getStartTime() != null && b.getEndTime() != null
                    ? Duration.between(b.getStartTime(), b.getEndTime()).toMinutes() : 0;
            double hours = mins / 60.0;
            BigDecimal fee = b.getActualFee() != null ? b.getActualFee()
                    : b.getEstimatedFee() != null ? b.getEstimatedFee() : BigDecimal.ZERO;
            if (ownedByA.contains(b.getEquipmentId())) {
                trend.setHoursProvided(Math.round((trend.getHoursProvided() + hours) * 100.0) / 100.0);
                trend.setFeesEarned(trend.getFeesEarned().add(fee).setScale(2, RoundingMode.HALF_UP));
            } else {
                trend.setHoursUsed(Math.round((trend.getHoursUsed() + hours) * 100.0) / 100.0);
                trend.setFeesOwed(trend.getFeesOwed().add(fee).setScale(2, RoundingMode.HALF_UP));
            }
            trend.setBookingsCount(trend.getBookingsCount() + 1);
        }

        // Agreement summaries
        List<AgreementSummaryDto> agreementSummaries = agreements.stream().map(a ->
                AgreementSummaryDto.builder()
                        .agreementId(a.getId())
                        .equipmentId(a.getEquipmentId())
                        .equipmentName(equipmentName(a.getEquipmentId()))
                        .ownerInstitutionId(a.getOwnerInstitutionId())
                        .ownerInstitutionName(institutionName(a.getOwnerInstitutionId()))
                        .partnerInstitutionId(a.getPartnerInstitutionId())
                        .partnerInstitutionName(institutionName(a.getPartnerInstitutionId()))
                        .startDate(a.getAgreementStartDate())
                        .endDate(a.getAgreementEndDate())
                        .status(a.getStatus())
                        .feePerHour(a.getFeePerHour())
                        .build()
        ).toList();

        return PartnershipReportDto.builder()
                .institutionAId(institutionAId)
                .institutionAName(institutionName(institutionAId))
                .institutionBId(institutionBId)
                .institutionBName(institutionName(institutionBId))
                .hoursAtoB(Math.round(hoursAtoB * 100.0) / 100.0)
                .feesAtoB(feesAtoB.setScale(2, RoundingMode.HALF_UP))
                .hoursBtoA(Math.round(hoursBtoA * 100.0) / 100.0)
                .feesBtoA(feesBtoA.setScale(2, RoundingMode.HALF_UP))
                .totalHours(Math.round((hoursAtoB + hoursBtoA) * 100.0) / 100.0)
                .balance(feesAtoB.subtract(feesBtoA).setScale(2, RoundingMode.HALF_UP))
                .bookingCount(bookingCount)
                .noShowRate(noShowRate)
                .monthlyTrends(new ArrayList<>(monthlyMap.values()))
                .agreements(agreementSummaries)
                .build();
    }

    // ---- Most Shared Equipment ----
    public List<MostSharedEquipmentDto> getMostSharedEquipment(Long institutionId, LocalDateTime start, LocalDateTime end,
                                                               String sortBy, String sortDir, int page, int size) {
        LocalDateTime resolvedStart = start != null ? start : LocalDateTime.now().minusMonths(6);
        LocalDateTime resolvedEnd = end != null ? end : LocalDateTime.now();

        List<Equipment> ownedEquipment = equipmentRepository.findAll().stream()
                .filter(e -> institutionId == null || institutionId.equals(e.getInstitutionId()))
                .toList();

        Set<Long> ownedEquipmentIds = ownedEquipment.stream().map(Equipment::getId).collect(Collectors.toSet());

        List<Booking> sharedBookings = bookingRepository.findAll().stream()
                .filter(b -> b.getSharingAgreementId() != null
                        && ownedEquipmentIds.contains(b.getEquipmentId())
                        && b.getStartTime() != null
                        && !b.getStartTime().isBefore(resolvedStart)
                        && !b.getStartTime().isAfter(resolvedEnd))
                .toList();

        List<Utilization> allUtils = utilizationRepository.findAll().stream()
                .filter(u -> ownedEquipmentIds.contains(u.getEquipmentId())
                        && u.getStartTime() != null
                        && !u.getStartTime().isBefore(resolvedStart)
                        && !u.getStartTime().isAfter(resolvedEnd))
                .toList();

        Map<Long, List<Booking>> bookingsByEquipment = sharedBookings.stream()
                .collect(Collectors.groupingBy(Booking::getEquipmentId));
        Map<Long, List<Utilization>> utilsByEquipment = allUtils.stream()
                .collect(Collectors.groupingBy(Utilization::getEquipmentId));

        List<MostSharedEquipmentDto> result = new ArrayList<>();

        for (Equipment eq : ownedEquipment) {
            List<Booking> eqBookings = bookingsByEquipment.getOrDefault(eq.getId(), Collections.emptyList());
            if (eqBookings.isEmpty()) continue;

            double minutesProvided = eqBookings.stream().mapToDouble(b -> {
                if (b.getStartTime() == null || b.getEndTime() == null) return 0;
                return Duration.between(b.getStartTime(), b.getEndTime()).toMinutes();
            }).sum();

            BigDecimal feesEarned = eqBookings.stream()
                    .filter(b -> "COMPLETED".equalsIgnoreCase(b.getStatus()))
                    .map(b -> b.getActualFee() != null ? b.getActualFee() : BigDecimal.ZERO)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);

            List<Utilization> eqUtils = utilsByEquipment.getOrDefault(eq.getId(), Collections.emptyList());
            double totalMinutes = eqUtils.stream().mapToDouble(u -> {
                if (u.getStartTime() == null) return 0;
                LocalDateTime endT = u.getEndTime() != null ? u.getEndTime() : LocalDateTime.now();
                return Duration.between(u.getStartTime(), endT).toMinutes();
            }).sum();
            double sharedMinutes = eqUtils.stream()
                    .filter(u -> "SHARED".equalsIgnoreCase(u.getUsageType()))
                    .mapToDouble(u -> {
                        if (u.getStartTime() == null) return 0;
                        LocalDateTime endT = u.getEndTime() != null ? u.getEndTime() : LocalDateTime.now();
                        return Duration.between(u.getStartTime(), endT).toMinutes();
                    }).sum();
            double externalSharePercent = totalMinutes > 0
                    ? Math.min(100.0, Math.round((sharedMinutes / totalMinutes) * 1000.0) / 10.0) : 0.0;

            result.add(MostSharedEquipmentDto.builder()
                    .equipmentId(eq.getId())
                    .equipmentName(eq.getName())
                    .assetTag(eq.getAssetTag())
                    .ownerInstitutionId(eq.getInstitutionId())
                    .ownerInstitutionName(institutionName(eq.getInstitutionId()))
                    .minutesProvided(minutesProvided)
                    .hoursProvided(Math.round(minutesProvided / 60.0 * 100.0) / 100.0)
                    .feesEarned(feesEarned.setScale(2, RoundingMode.HALF_UP))
                    .externalSharePercent(externalSharePercent)
                    .bookingCount((long) eqBookings.size())
                    .build());
        }

        Comparator<MostSharedEquipmentDto> comparator = switch (sortBy != null ? sortBy : "minutesProvided") {
            case "equipmentName" -> Comparator.comparing(MostSharedEquipmentDto::getEquipmentName, String.CASE_INSENSITIVE_ORDER);
            case "hoursProvided" -> Comparator.comparingDouble(MostSharedEquipmentDto::getHoursProvided);
            case "feesEarned" -> Comparator.comparing(MostSharedEquipmentDto::getFeesEarned);
            case "externalSharePercent" -> Comparator.comparingDouble(MostSharedEquipmentDto::getExternalSharePercent);
            case "bookingCount" -> Comparator.comparingLong(MostSharedEquipmentDto::getBookingCount);
            default -> Comparator.comparingDouble(MostSharedEquipmentDto::getMinutesProvided);
        };
        if (!"asc".equalsIgnoreCase(sortDir)) {
            comparator = comparator.reversed();
        }
        result.sort(comparator);
        int fromIdx = page * size;
        int toIdx = Math.min(fromIdx + size, result.size());
        if (fromIdx >= result.size()) return Collections.emptyList();
        return result.subList(fromIdx, toIdx);
    }
}
