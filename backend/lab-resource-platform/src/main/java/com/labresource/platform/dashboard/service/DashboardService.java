package com.labresource.platform.dashboard.service;

import com.labresource.platform.analytics.dto.*;
import com.labresource.platform.analytics.entity.DailyUtilizationSnapshot;
import com.labresource.platform.analytics.repository.DailyUtilizationSnapshotRepository;
import com.labresource.platform.analytics.service.UtilizationAnalyticsService;
import com.labresource.platform.billing.dto.DepartmentBudgetDto;
import com.labresource.platform.billing.dto.FinancialSummaryDto;
import com.labresource.platform.billing.entity.UsageCharge;
import com.labresource.platform.billing.repository.UsageChargeRepository;
import com.labresource.platform.billing.service.BudgetService;
import com.labresource.platform.billing.service.FinancialSummaryService;
import com.labresource.platform.billing.service.UsageChargeService;
import com.labresource.platform.booking.entity.Booking;
import com.labresource.platform.booking.repository.BookingRepository;
import com.labresource.platform.booking.waitlist.entity.WaitlistEntry;
import com.labresource.platform.booking.waitlist.repository.WaitlistRepository;
import com.labresource.platform.calibration.dto.CalibrationOverviewDto;
import com.labresource.platform.calibration.service.CalibrationTrackingService;
import com.labresource.platform.dashboard.dto.*;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.institution.entity.Department;
import com.labresource.platform.institution.repository.DepartmentRepository;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.repository.PreventiveScheduleRepository;
import com.labresource.platform.maintenance.repository.WorkOrderRepository;
import com.labresource.platform.notification.dto.NotificationDto;
import com.labresource.platform.notification.repository.NotificationDeliveryRepository;
import com.labresource.platform.notification.service.NotificationService;
import com.labresource.platform.sharing.dto.SharingAnalyticsSummaryDto;
import com.labresource.platform.sharing.entity.SharingAccessRequest;
import com.labresource.platform.sharing.repository.SharingAccessRequestRepository;
import com.labresource.platform.sharing.service.SharingAnalyticsService;
import com.labresource.platform.user.entity.Role;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.RoleRepository;
import com.labresource.platform.user.repository.UserRepository;
import com.labresource.platform.user.repository.UserRoleRepository;
import com.labresource.platform.utilization.entity.Utilization;
import com.labresource.platform.utilization.repository.UtilizationRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class DashboardService {

    private final BookingRepository bookingRepository;
    private final EquipmentRepository equipmentRepository;
    private final UtilizationRepository utilizationRepository;
    private final UtilizationAnalyticsService utilizationAnalyticsService;
    private final DailyUtilizationSnapshotRepository snapshotRepository;
    private final UsageChargeService usageChargeService;
    private final UsageChargeRepository usageChargeRepository;
    private final WaitlistRepository waitlistRepository;
    private final NotificationService notificationService;
    private final NotificationDeliveryRepository deliveryRepository;
    private final WorkOrderRepository workOrderRepository;
    private final PreventiveScheduleRepository scheduleRepository;
    private final CalibrationTrackingService calibrationTrackingService;
    private final SharingAnalyticsService sharingAnalyticsService;
    private final SharingAccessRequestRepository sharingRequestRepository;
    private final BudgetService budgetService;
    private final FinancialSummaryService financialSummaryService;
    private final DepartmentRepository departmentRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RoleRepository roleRepository;

    @Value("${app.procurement.high-demand-booking-rate:80.0}")
    private double highDemandBookingRate;

    @Value("${app.procurement.high-demand-waitlist-min:3}")
    private long highDemandWaitlistMin;

    @Value("${app.procurement.low-utilization-max:20.0}")
    private double lowUtilizationMax;

    @Value("${app.procurement.high-maintenance-cost-ratio:0.30}")
    private double highMaintenanceCostRatio;

    public DashboardService(
            BookingRepository bookingRepository,
            EquipmentRepository equipmentRepository,
            UtilizationRepository utilizationRepository,
            UtilizationAnalyticsService utilizationAnalyticsService,
            DailyUtilizationSnapshotRepository snapshotRepository,
            UsageChargeService usageChargeService,
            UsageChargeRepository usageChargeRepository,
            WaitlistRepository waitlistRepository,
            NotificationService notificationService,
            NotificationDeliveryRepository deliveryRepository,
            WorkOrderRepository workOrderRepository,
            PreventiveScheduleRepository scheduleRepository,
            CalibrationTrackingService calibrationTrackingService,
            SharingAnalyticsService sharingAnalyticsService,
            SharingAccessRequestRepository sharingRequestRepository,
            BudgetService budgetService,
            FinancialSummaryService financialSummaryService,
            DepartmentRepository departmentRepository,
            UserRepository userRepository,
            UserRoleRepository userRoleRepository,
            RoleRepository roleRepository) {
        this.bookingRepository = bookingRepository;
        this.equipmentRepository = equipmentRepository;
        this.utilizationRepository = utilizationRepository;
        this.utilizationAnalyticsService = utilizationAnalyticsService;
        this.snapshotRepository = snapshotRepository;
        this.usageChargeService = usageChargeService;
        this.usageChargeRepository = usageChargeRepository;
        this.waitlistRepository = waitlistRepository;
        this.notificationService = notificationService;
        this.deliveryRepository = deliveryRepository;
        this.workOrderRepository = workOrderRepository;
        this.scheduleRepository = scheduleRepository;
        this.calibrationTrackingService = calibrationTrackingService;
        this.sharingAnalyticsService = sharingAnalyticsService;
        this.sharingRequestRepository = sharingRequestRepository;
        this.budgetService = budgetService;
        this.financialSummaryService = financialSummaryService;
        this.departmentRepository = departmentRepository;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.roleRepository = roleRepository;
    }

    // ---- 1. Researcher / Student Dashboard (NO CACHING) ----

    @Transactional(readOnly = true)
    public ResearcherDashboardDto getResearcherDashboard(Long userId, Long institutionId) {
        LocalDateTime now = LocalDateTime.now();
        List<Booking> userBookings = bookingRepository.findByUserId(userId);
        List<Equipment> instEquipment = equipmentRepository.findAll().stream()
                .filter(e -> institutionId == null || Objects.equals(institutionId, e.getInstitutionId()))
                .toList();
        Map<Long, Equipment> eqMap = new HashMap<>();
        for (Equipment e : instEquipment) eqMap.put(e.getId(), e);

        List<ResearcherDashboardDto.UpcomingBookingItem> upcoming = userBookings.stream()
                .filter(b -> List.of("PENDING_APPROVAL", "CONFIRMED", "APPROVED", "IN_USE").contains(b.getStatus().toUpperCase()))
                .filter(b -> b.getEndTime() == null || !b.getEndTime().isBefore(now))
                .sorted(Comparator.comparing(Booking::getStartTime, Comparator.nullsLast(Comparator.naturalOrder())))
                .limit(5)
                .map(b -> {
                    Equipment eq = eqMap.get(b.getEquipmentId());
                    return ResearcherDashboardDto.UpcomingBookingItem.builder()
                            .bookingId(b.getId())
                            .equipmentId(b.getEquipmentId())
                            .equipmentName(eq != null ? eq.getName() : "Equipment #" + b.getEquipmentId())
                            .status(b.getStatus())
                            .startTime(b.getStartTime())
                            .endTime(b.getEndTime())
                            .build();
                })
                .toList();

        Map<String, Long> availability = new LinkedHashMap<>();
        for (Equipment e : instEquipment) {
            if (!"RETIRED".equalsIgnoreCase(e.getStatus())) {
                availability.merge(e.getStatus(), 1L, Long::sum);
            }
        }

        LocalDateTime ninetyDaysAgo = now.minusDays(90);
        Map<String, Long> bookingsByStatus = new LinkedHashMap<>();
        long noShowCount = 0;
        for (Booking b : userBookings) {
            if (b.getStartTime() != null && b.getStartTime().isBefore(ninetyDaysAgo)) continue;
            bookingsByStatus.merge(b.getStatus(), 1L, Long::sum);
            if ("NO_SHOW".equalsIgnoreCase(b.getStatus())) noShowCount++;
        }

        double hoursUsed = utilizationRepository.findAll().stream()
                .filter(u -> Objects.equals(userId, u.getUserId()))
                .filter(u -> u.getStartTime() != null && !u.getStartTime().isBefore(ninetyDaysAgo))
                .mapToDouble(u -> u.getActualHours() != null ? u.getActualHours() : 0.0)
                .sum();

        BigDecimal usageCost = usageChargeService.getMyCharges(
                userId, now.minusDays(90).toLocalDate(), now.toLocalDate(), 0, 1).getTotalAmount();

        List<WaitlistEntry> myWaitlist = waitlistRepository.findByUserIdOrderByCreatedAtDesc(userId);
        long waiting = myWaitlist.stream().filter(w -> "WAITING".equalsIgnoreCase(w.getStatus())).count();
        long offered = myWaitlist.stream().filter(w -> "OFFERED".equalsIgnoreCase(w.getStatus())).count();
        List<ResearcherDashboardDto.WaitlistOfferItem> offers = myWaitlist.stream()
                .filter(w -> "OFFERED".equalsIgnoreCase(w.getStatus()))
                .map(w -> {
                    Equipment eq = eqMap.get(w.getEquipmentId());
                    return ResearcherDashboardDto.WaitlistOfferItem.builder()
                            .waitlistId(w.getId())
                            .equipmentId(w.getEquipmentId())
                            .equipmentName(eq != null ? eq.getName() : "Equipment #" + w.getEquipmentId())
                            .requestedStartTime(w.getRequestedStartTime())
                            .requestedEndTime(w.getRequestedEndTime())
                            .expiresAt(w.getExpiresAt())
                            .build();
                })
                .toList();

        NotificationDto.PageResponse notifPage = notificationService.getMyNotifications(userId, null, null, 0, 3);
        List<ResearcherDashboardDto.RecommendedEquipmentItem> recs = buildRecommendations(
                userId, institutionId, userBookings, instEquipment, now);

        return ResearcherDashboardDto.builder()
                .upcomingBookings(upcoming)
                .equipmentAvailabilityByStatus(availability)
                .usageSummary(ResearcherDashboardDto.UsageSummary90d.builder()
                        .bookingsByStatus(bookingsByStatus)
                        .hoursUsed(Math.round(hoursUsed * 100.0) / 100.0)
                        .noShowCount(noShowCount)
                        .usageCost(usageCost != null ? usageCost : BigDecimal.ZERO)
                        .build())
                .waitlist(ResearcherDashboardDto.WaitlistSummary.builder()
                        .waitingCount(waiting)
                        .offeredCount(offered)
                        .offers(offers)
                        .build())
                .unreadNotificationCount(notifPage.getUnreadCount())
                .latestNotifications(notifPage.getContent())
                .recommendedEquipment(recs)
                .build();
    }

    private List<ResearcherDashboardDto.RecommendedEquipmentItem> buildRecommendations(
            Long userId, Long institutionId, List<Booking> userBookings, List<Equipment> instEquipment, LocalDateTime now) {
        LocalDateTime cutoff180 = now.minusDays(180);
        Map<Long, Equipment> eqMap = new HashMap<>();
        for (Equipment e : instEquipment) eqMap.put(e.getId(), e);

        Set<Long> previouslyBookedIds = new HashSet<>();
        Map<String, Long> categoryCounts = new HashMap<>();
        for (Booking b : userBookings) {
            if (b.getStartTime() != null && !b.getStartTime().isBefore(cutoff180)) {
                previouslyBookedIds.add(b.getEquipmentId());
                Equipment eq = eqMap.get(b.getEquipmentId());
                if (eq != null && eq.getCategory() != null) {
                    categoryCounts.merge(eq.getCategory(), 1L, Long::sum);
                }
            }
        }

        // Reuse existing utilization service once for the institution (no per-equipment query)
        Map<Long, Double> utilRateMap = new HashMap<>();
        if (institutionId != null) {
            for (EquipmentUtilizationRateDto rate : utilizationAnalyticsService.getEquipmentUtilizationRates(
                    institutionId, null, now.minusDays(30), now, null)) {
                utilRateMap.put(rate.getEquipmentId(), rate.getUtilizationRate() != null ? rate.getUtilizationRate() : 0.0);
            }
        }

        List<Equipment> available = instEquipment.stream()
                .filter(e -> "AVAILABLE".equalsIgnoreCase(e.getStatus()))
                .toList();

        if (!categoryCounts.isEmpty()) {
            List<String> rankedCategories = categoryCounts.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .map(Map.Entry::getKey)
                    .toList();

            List<ResearcherDashboardDto.RecommendedEquipmentItem> recs = new ArrayList<>();
            for (String cat : rankedCategories) {
                available.stream()
                        .filter(e -> cat.equalsIgnoreCase(e.getCategory()) && !previouslyBookedIds.contains(e.getId()))
                        .sorted(Comparator.comparingDouble(e -> utilRateMap.getOrDefault(e.getId(), 0.0)))
                        .forEach(e -> {
                            if (recs.size() < 5) {
                                recs.add(ResearcherDashboardDto.RecommendedEquipmentItem.builder()
                                        .equipmentId(e.getId())
                                        .name(e.getName())
                                        .assetTag(e.getAssetTag())
                                        .category(e.getCategory())
                                        .labLocation(e.getLabLocation())
                                        .recentUtilizationPercent(utilRateMap.getOrDefault(e.getId(), 0.0))
                                        .reason("Matches your top category (" + cat + ") with low recent utilization")
                                        .build());
                            }
                        });
                if (recs.size() >= 5) break;
            }
            if (!recs.isEmpty()) return recs;
        }

        // Fallback: no booking history -> institution's most-booked equipment from last 90 days
        LocalDateTime cutoff90 = now.minusDays(90);
        Map<Long, Long> bookingCounts90 = new HashMap<>();
        for (Booking b : bookingRepository.findAll()) {
            if (eqMap.containsKey(b.getEquipmentId()) && b.getStartTime() != null && !b.getStartTime().isBefore(cutoff90)) {
                bookingCounts90.merge(b.getEquipmentId(), 1L, Long::sum);
            }
        }
        return available.stream()
                .sorted(Comparator.comparingLong((Equipment e) -> bookingCounts90.getOrDefault(e.getId(), 0L)).reversed())
                .limit(5)
                .map(e -> ResearcherDashboardDto.RecommendedEquipmentItem.builder()
                        .equipmentId(e.getId())
                        .name(e.getName())
                        .assetTag(e.getAssetTag())
                        .category(e.getCategory())
                        .labLocation(e.getLabLocation())
                        .recentUtilizationPercent(utilRateMap.getOrDefault(e.getId(), 0.0))
                        .reason("Popular equipment in your institution over the last 90 days")
                        .build())
                .toList();
    }

    // ---- 2. Lab Manager / Department Head Dashboard ----

    @Transactional(readOnly = true)
    public ManagerDashboardDto getManagerDashboard(Long institutionId, Long departmentId, boolean isLabManager, int days) {
        int safeDays = days > 0 ? days : 30;
        LocalDateTime end = LocalDateTime.now();
        LocalDateTime start = end.minusDays(safeDays);

        List<Equipment> scopedEq = equipmentRepository.findAll().stream()
                .filter(e -> Objects.equals(institutionId, e.getInstitutionId()))
                .filter(e -> departmentId == null || Objects.equals(departmentId, e.getDepartmentId()))
                .filter(e -> !"RETIRED".equalsIgnoreCase(e.getStatus()))
                .toList();
        Set<Long> scopedEqIds = new HashSet<>();
        Map<Long, Equipment> eqMap = new HashMap<>();
        for (Equipment e : scopedEq) {
            scopedEqIds.add(e.getId());
            eqMap.put(e.getId(), e);
        }

        List<EquipmentUtilizationRateDto> utilRates = utilizationAnalyticsService.getEquipmentUtilizationRates(
                institutionId, departmentId, start, end, null);
        double actualUtil = utilRates.isEmpty() ? 0.0
                : utilRates.stream().filter(r -> r.getUtilizationRate() != null)
                        .mapToDouble(EquipmentUtilizationRateDto::getUtilizationRate).average().orElse(0.0);
        double targetUtil = 75.0;

        List<Booking> scopedBookings = bookingRepository.findAll().stream()
                .filter(b -> scopedEqIds.contains(b.getEquipmentId()))
                .filter(b -> b.getStartTime() != null && !b.getStartTime().isBefore(start) && !b.getStartTime().isAfter(end))
                .toList();

        Set<Long> bookedEqIds = new HashSet<>();
        long noShowCount = 0;
        for (Booking b : scopedBookings) {
            bookedEqIds.add(b.getEquipmentId());
            if ("NO_SHOW".equalsIgnoreCase(b.getStatus())) noShowCount++;
        }
        double adoptionPct = scopedEq.isEmpty() ? 0.0 : Math.round((bookedEqIds.size() * 10000.0) / scopedEq.size()) / 100.0;
        double noShowRate = scopedBookings.isEmpty() ? 0.0 : Math.round((noShowCount * 10000.0) / scopedBookings.size()) / 100.0;

        HeatmapDataDto heatmap = utilizationAnalyticsService.getHeatmapData(institutionId, departmentId, null, start, end);

        List<ManagerDashboardDto.HighDemandEquipmentItem> highDemand = new ArrayList<>();
        for (EquipmentUtilizationRateDto rate : utilRates) {
            double util = rate.getUtilizationRate() != null ? rate.getUtilizationRate() : 0.0;
            if (util >= highDemandBookingRate) {
                long wl = waitlistRepository.countByEquipmentIdAndStatus(rate.getEquipmentId(), "WAITING");
                highDemand.add(ManagerDashboardDto.HighDemandEquipmentItem.builder()
                        .equipmentId(rate.getEquipmentId())
                        .name(rate.getEquipmentName())
                        .category(eqMap.containsKey(rate.getEquipmentId()) ? eqMap.get(rate.getEquipmentId()).getCategory() : null)
                        .bookingRatePercent(util)
                        .waitlistCount(wl)
                        .build());
            }
        }

        Map<String, Long> openWoByStatus = new LinkedHashMap<>();
        List<ManagerDashboardDto.UnderMaintenanceItem> underMaint = new ArrayList<>();
        for (WorkOrder wo : workOrderRepository.findByInstitutionIdOrderByCreatedAtDesc(institutionId)) {
            if (!scopedEqIds.contains(wo.getEquipmentId())) continue;
            if (List.of("OPEN", "ASSIGNED", "IN_PROGRESS").contains(wo.getStatus().toUpperCase())) {
                openWoByStatus.merge(wo.getStatus(), 1L, Long::sum);
            }
            if ("IN_PROGRESS".equalsIgnoreCase(wo.getStatus())) {
                Equipment eq = eqMap.get(wo.getEquipmentId());
                underMaint.add(ManagerDashboardDto.UnderMaintenanceItem.builder()
                        .equipmentId(wo.getEquipmentId())
                        .name(eq != null ? eq.getName() : "Equipment #" + wo.getEquipmentId())
                        .assetTag(eq != null ? eq.getAssetTag() : null)
                        .workOrderId(wo.getId())
                        .workOrderNumber(wo.getWorkOrderNumber())
                        .build());
            }
        }

        LocalDate schedCutoff = LocalDate.now().plusDays(7);
        long dueSchedules = scheduleRepository.findByInstitutionIdOrderByNextDueDateAsc(institutionId).stream()
                .filter(s -> Boolean.TRUE.equals(s.getActive()) && scopedEqIds.contains(s.getEquipmentId()))
                .filter(s -> s.getNextDueDate() != null && !s.getNextDueDate().isAfter(schedCutoff))
                .count();

        Map<String, Long> calCounts = new LinkedHashMap<>();
        for (CalibrationOverviewDto c : calibrationTrackingService.getOverview(
                institutionId, departmentId, null, null, null, null, 0, 5000).getContent()) {
            calCounts.merge(c.getCalibrationState(), 1L, Long::sum);
        }

        List<ManagerDashboardDto.PendingApprovalItem> pendingBookings = isLabManager
                ? bookingRepository.findAll().stream()
                .filter(b -> scopedEqIds.contains(b.getEquipmentId()))
                .filter(b -> "PENDING".equalsIgnoreCase(b.getStatus()) || "PENDING_APPROVAL".equalsIgnoreCase(b.getStatus()))
                .limit(10)
                .map(b -> ManagerDashboardDto.PendingApprovalItem.builder()
                        .bookingId(b.getId())
                        .equipmentId(b.getEquipmentId())
                        .equipmentName(eqMap.containsKey(b.getEquipmentId()) ? eqMap.get(b.getEquipmentId()).getName() : "#" + b.getEquipmentId())
                        .requesterName(userName(b.getUserId()))
                        .startTime(b.getStartTime() != null ? b.getStartTime().toString() : null)
                        .endTime(b.getEndTime() != null ? b.getEndTime().toString() : null)
                        .build())
                .toList()
                : Collections.emptyList();

        List<ManagerDashboardDto.DepartmentSharingRequestItem> deptSharing = !isLabManager && departmentId != null
                ? sharingRequestRepository.findAll().stream()
                .filter(r -> userRepository.findById(r.getRequesterUserId())
                        .map(u -> Objects.equals(departmentId, u.getDepartmentId())).orElse(false))
                .limit(10)
                .map(r -> ManagerDashboardDto.DepartmentSharingRequestItem.builder()
                        .requestId(r.getId())
                        .equipmentName(equipmentRepository.findById(r.getEquipmentId()).map(Equipment::getName).orElse("#" + r.getEquipmentId()))
                        .requesterName(userName(r.getRequesterUserId()))
                        .status(r.getStatus())
                        .startDate(r.getStartDate())
                        .endDate(r.getEndDate())
                        .build())
                .toList()
                : Collections.emptyList();

        return ManagerDashboardDto.builder()
                .scope(isLabManager ? "INSTITUTION" : "DEPARTMENT")
                .departmentId(departmentId)
                .periodDays(safeDays)
                .actualUtilizationPercent(Math.round(actualUtil * 100.0) / 100.0)
                .targetUtilizationPercent(targetUtil)
                .bookingAdoptionPercent(adoptionPct)
                .noShowRatePercent(noShowRate)
                .utilizationHeatmap(heatmap)
                .highDemandEquipment(highDemand)
                .openWorkOrdersByStatus(openWoByStatus)
                .equipmentUnderMaintenance(underMaint)
                .dueSoonOrOverdueSchedulesCount(dueSchedules)
                .calibrationCountsByState(calCounts)
                .pendingBookingApprovals(pendingBookings)
                .departmentSharingRequests(deptSharing)
                .build();
    }

    // ---- 3. Institution Administrator Dashboard ----

    @Transactional(readOnly = true)
    public InstitutionDashboardDto getInstitutionDashboard(Long institutionId, int days) {
        int safeDays = days > 0 ? days : 30;
        LocalDateTime end = LocalDateTime.now();
        LocalDateTime start = end.minusDays(safeDays);

        InstitutionUtilizationSummaryDto instUtil = utilizationAnalyticsService.getInstitutionUtilization(institutionId, start, end, null);
        List<DepartmentUtilizationSummaryDto> deptUtils = utilizationAnalyticsService.getDepartmentUtilization(institutionId, start, end, null);

        List<DailyUtilizationSnapshot> snaps = snapshotRepository
                .findByInstitutionIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                        institutionId, LocalDate.now().minusMonths(6), LocalDate.now());
        Map<String, List<DailyUtilizationSnapshot>> byMonth = new TreeMap<>();
        for (DailyUtilizationSnapshot s : snaps) {
            String ym = s.getSnapshotDate().toString().substring(0, 7);
            byMonth.computeIfAbsent(ym, k -> new ArrayList<>()).add(s);
        }
        List<InstitutionDashboardDto.MonthlyTrendPoint> trends = byMonth.entrySet().stream()
                .map(e -> {
                    double avg = e.getValue().stream()
                            .filter(s -> s.getUtilizationRate() != null)
                            .mapToDouble(DailyUtilizationSnapshot::getUtilizationRate).average().orElse(0.0);
                    double hours = e.getValue().stream().mapToDouble(DailyUtilizationSnapshot::getUsedMinutes).sum() / 60.0;
                    return InstitutionDashboardDto.MonthlyTrendPoint.builder()
                            .month(e.getKey())
                            .utilizationPercent(Math.round(avg * 100.0) / 100.0)
                            .usedHours(Math.round(hours * 100.0) / 100.0)
                            .build();
                })
                .toList();

        List<IdleTimeReportDto> idleAlerts = utilizationAnalyticsService.getIdleTimeReports(institutionId, null, start, end, null, null).stream()
                .filter(r -> Boolean.TRUE.equals(r.getIdleAlert()))
                .limit(10)
                .toList();

        SharingAnalyticsSummaryDto sharing = sharingAnalyticsService.getSummary(institutionId, start, end);

        // Cross-department sharing: internal usage where user's department != equipment's department
        Map<Long, Equipment> eqMap = new HashMap<>();
        for (Equipment e : equipmentRepository.findAll()) {
            if (Objects.equals(institutionId, e.getInstitutionId())) eqMap.put(e.getId(), e);
        }
        Map<Long, String> deptNames = new HashMap<>();
        for (Department d : departmentRepository.findAll()) deptNames.put(d.getId(), d.getName());

        double crossDeptHours = 0.0;
        Map<String, Double> pairHours = new HashMap<>();
        for (UsageCharge c : usageChargeRepository.findByEquipmentInstitutionIdOrderByUsageDateDesc(institutionId)) {
            if (!"INTERNAL".equalsIgnoreCase(c.getChargeType())) continue;
            if (c.getUsageDate() == null || c.getUsageDate().isBefore(start) || c.getUsageDate().isAfter(end)) continue;
            Equipment eq = eqMap.get(c.getEquipmentId());
            if (eq == null || eq.getDepartmentId() == null || c.getDepartmentId() == null) continue;
            if (!Objects.equals(eq.getDepartmentId(), c.getDepartmentId())) {
                double hrs = (c.getActualMinutes() != null ? c.getActualMinutes() : 0L) / 60.0;
                crossDeptHours += hrs;
                String key = deptNames.getOrDefault(eq.getDepartmentId(), "Dept #" + eq.getDepartmentId())
                        + " -> " + deptNames.getOrDefault(c.getDepartmentId(), "Dept #" + c.getDepartmentId());
                pairHours.merge(key, hrs, Double::sum);
            }
        }
        List<InstitutionDashboardDto.DepartmentPairDto> topPairs = pairHours.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .limit(5)
                .map(e -> {
                    String[] parts = e.getKey().split(" -> ", 2);
                    return InstitutionDashboardDto.DepartmentPairDto.builder()
                            .ownerDepartment(parts[0])
                            .userDepartment(parts.length > 1 ? parts[1] : "")
                            .hours(Math.round(e.getValue() * 100.0) / 100.0)
                            .build();
                })
                .toList();

        FinancialSummaryDto financialSummary = financialSummaryService.getSummary(institutionId, start.toLocalDate(), end.toLocalDate());
        List<DepartmentBudgetDto> budgets = budgetService.listBudgets(institutionId, LocalDate.now().getYear(), null);

        return InstitutionDashboardDto.builder()
                .institutionId(institutionId)
                .periodDays(safeDays)
                .institutionUtilizationPercent(instUtil != null && instUtil.getOverallUtilizationRate() != null ? instUtil.getOverallUtilizationRate() : 0.0)
                .institutionTargetPercent(75.0)
                .departmentUtilizations(deptUtils)
                .monthlyUtilizationTrends(trends)
                .idleEquipmentAlerts(idleAlerts)
                .sharingSummary(InstitutionDashboardDto.SharingSummary.builder()
                        .outgoingHours(sharing != null && sharing.getHoursProvided() != null ? sharing.getHoursProvided() : 0.0)
                        .incomingHours(sharing != null && sharing.getHoursUsed() != null ? sharing.getHoursUsed() : 0.0)
                        .feesEarned(sharing != null && sharing.getFeesEarned() != null ? sharing.getFeesEarned() : BigDecimal.ZERO)
                        .feesPaid(sharing != null && sharing.getFeesOwed() != null ? sharing.getFeesOwed() : BigDecimal.ZERO)
                        .activeAgreements(sharing != null && sharing.getActiveAgreements() != null ? sharing.getActiveAgreements() : 0L)
                        .build())
                .crossDepartmentSharingHours(Math.round(crossDeptHours * 100.0) / 100.0)
                .topDepartmentPairs(topPairs)
                .financialSummary(financialSummary)
                .budgets(budgets)
                .build();
    }

    // ---- 4. Procurement Recommendations ----

    @Transactional(readOnly = true)
    public List<ProcurementRecommendationDto.Item> getProcurementRecommendations(Long institutionId) {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff90 = now.minusDays(90);
        LocalDateTime cutoff12m = now.minusMonths(12);

        List<Equipment> instEq = equipmentRepository.findAll().stream()
                .filter(e -> Objects.equals(institutionId, e.getInstitutionId()))
                .filter(e -> !"RETIRED".equalsIgnoreCase(e.getStatus()))
                .toList();

        List<EquipmentUtilizationRateDto> rates90 = utilizationAnalyticsService.getEquipmentUtilizationRates(
                institutionId, null, cutoff90, now, null);
        Map<Long, EquipmentUtilizationRateDto> rateMap = new HashMap<>();
        for (EquipmentUtilizationRateDto r : rates90) rateMap.put(r.getEquipmentId(), r);

        List<ProcurementRecommendationDto.Item> items = new ArrayList<>();

        // 1. HIGH_DEMAND: Category avg booking rate >= 80% with >= 3 waitlist entries in last 90 days
        Map<String, List<Equipment>> byCategory = new HashMap<>();
        for (Equipment e : instEq) {
            if (e.getCategory() != null) byCategory.computeIfAbsent(e.getCategory(), k -> new ArrayList<>()).add(e);
        }
        List<WaitlistEntry> recentWaitlist = waitlistRepository.findAll().stream()
                .filter(w -> w.getCreatedAt() != null && !w.getCreatedAt().isBefore(cutoff90))
                .toList();

        for (Map.Entry<String, List<Equipment>> entry : byCategory.entrySet()) {
            String cat = entry.getKey();
            Set<Long> catEqIds = new HashSet<>();
            double sumRate = 0.0;
            for (Equipment e : entry.getValue()) {
                catEqIds.add(e.getId());
                EquipmentUtilizationRateDto r = rateMap.get(e.getId());
                if (r != null) sumRate += r.getUtilizationRate();
            }
            double avgRate = entry.getValue().isEmpty() ? 0.0 : sumRate / entry.getValue().size();
            long waitlistCount = recentWaitlist.stream().filter(w -> catEqIds.contains(w.getEquipmentId())).count();
            if (avgRate >= highDemandBookingRate && waitlistCount >= highDemandWaitlistMin) {
                items.add(ProcurementRecommendationDto.Item.builder()
                        .reasonCode("HIGH_DEMAND")
                        .category(cat)
                        .description("Category '" + cat + "' has high utilization (" + String.format("%.1f%%", avgRate) + ") and " + waitlistCount + " waitlist entries.")
                        .metrics(Map.of("avgUtilizationPercent", Math.round(avgRate * 100.0) / 100.0, "waitlistCount", waitlistCount))
                        .build());
            }
        }

        // 2. LOW_UTILIZATION (< 20% in last 90 days) & 3. HIGH_MAINTENANCE (12m cost >= 30% of purchase cost)
        Map<Long, BigDecimal> maint12m = new HashMap<>();
        for (WorkOrder wo : workOrderRepository.findByInstitutionIdOrderByCreatedAtDesc(institutionId)) {
            if ("COMPLETED".equalsIgnoreCase(wo.getStatus()) && wo.getCost() != null
                    && wo.getDowntimeEnd() != null && !wo.getDowntimeEnd().isBefore(cutoff12m)) {
                maint12m.merge(wo.getEquipmentId(), wo.getCost(), BigDecimal::add);
            }
        }

        for (Equipment e : instEq) {
            EquipmentUtilizationRateDto r = rateMap.get(e.getId());
            double util = r != null ? r.getUtilizationRate() : 0.0;
            if (util < lowUtilizationMax) {
                items.add(ProcurementRecommendationDto.Item.builder()
                        .reasonCode("LOW_UTILIZATION")
                        .equipmentId(e.getId())
                        .equipmentName(e.getName())
                        .category(e.getCategory())
                        .description("Equipment utilization in the last 90 days is " + String.format("%.1f%%", util) + " (below " + lowUtilizationMax + "%).")
                        .metrics(Map.of("utilizationPercent", Math.round(util * 100.0) / 100.0))
                        .build());
            }
            if (e.getPurchaseCost() != null && e.getPurchaseCost().compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal mc = maint12m.getOrDefault(e.getId(), BigDecimal.ZERO);
                double ratio = mc.divide(e.getPurchaseCost(), 4, RoundingMode.HALF_UP).doubleValue();
                if (ratio >= highMaintenanceCostRatio) {
                    items.add(ProcurementRecommendationDto.Item.builder()
                            .reasonCode("HIGH_MAINTENANCE")
                            .equipmentId(e.getId())
                            .equipmentName(e.getName())
                            .category(e.getCategory())
                            .description("12-month maintenance cost is " + String.format("%.1f%%", ratio * 100.0) + " of purchase cost.")
                            .metrics(Map.of("maintenanceCost12m", mc, "purchaseCost", e.getPurchaseCost(), "ratioPercent", Math.round(ratio * 10000.0) / 100.0))
                            .build());
                }
            }
        }
        return items;
    }

    // ---- 5. Equipment Lifecycle & ROI ----

    @Transactional(readOnly = true)
    public ProcurementRecommendationDto.LifecyclePage getEquipmentLifecycle(
            Long institutionId, String sortBy, String sortDir, int page, int size) {
        LocalDate today = LocalDate.now();
        List<Equipment> instEq = equipmentRepository.findAll().stream()
                .filter(e -> Objects.equals(institutionId, e.getInstitutionId()))
                .toList();

        Map<Long, String> calStateMap = new HashMap<>();
        for (CalibrationOverviewDto c : calibrationTrackingService.getOverview(
                institutionId, null, null, null, null, null, 0, 5000).getContent()) {
            calStateMap.put(c.getEquipmentId(), c.getCalibrationState());
        }

        Map<Long, Long> woCount = new HashMap<>();
        Map<Long, Long> downtimeMins = new HashMap<>();
        Map<Long, Double> maintCost = new HashMap<>();
        for (WorkOrder wo : workOrderRepository.findByInstitutionIdOrderByCreatedAtDesc(institutionId)) {
            woCount.merge(wo.getEquipmentId(), 1L, Long::sum);
            if (wo.getDowntimeMinutes() != null) downtimeMins.merge(wo.getEquipmentId(), wo.getDowntimeMinutes(), Long::sum);
            if ("COMPLETED".equalsIgnoreCase(wo.getStatus()) && wo.getCost() != null) {
                maintCost.merge(wo.getEquipmentId(), wo.getCost().doubleValue(), Double::sum);
            }
        }

        Map<Long, Double> usageCharges = new HashMap<>();
        for (UsageCharge c : usageChargeRepository.findByEquipmentInstitutionIdOrderByUsageDateDesc(institutionId)) {
            if (c.getAmount() != null) {
                usageCharges.merge(c.getEquipmentId(), c.getAmount().doubleValue(), Double::sum);
            }
        }

        List<ProcurementRecommendationDto.LifecycleItem> rows = new ArrayList<>();
        for (Equipment e : instEq) {
            Double ageYears = e.getPurchaseDate() != null
                    ? Math.round((ChronoUnit.DAYS.between(e.getPurchaseDate(), today) / 365.25) * 10.0) / 10.0
                    : null;
            Double purchaseCost = e.getPurchaseCost() != null ? e.getPurchaseCost().doubleValue() : null;
            double mc = Math.round(maintCost.getOrDefault(e.getId(), 0.0) * 100.0) / 100.0;
            double uc = Math.round(usageCharges.getOrDefault(e.getId(), 0.0) * 100.0) / 100.0;
            Double roi = (purchaseCost != null && purchaseCost > 0.0)
                    ? Math.round(((uc - mc) / purchaseCost) * 10000.0) / 100.0
                    : null;

            rows.add(ProcurementRecommendationDto.LifecycleItem.builder()
                    .equipmentId(e.getId())
                    .equipmentName(e.getName())
                    .assetTag(e.getAssetTag())
                    .ageYears(ageYears)
                    .status(e.getStatus())
                    .latestCalibrationState(calStateMap.getOrDefault(e.getId(), "NONE"))
                    .workOrderCount(woCount.getOrDefault(e.getId(), 0L))
                    .downtimeMinutes(downtimeMins.getOrDefault(e.getId(), 0L))
                    .purchaseCost(purchaseCost)
                    .maintenanceCost(mc)
                    .usageCharges(uc)
                    .roiPercent(roi)
                    .build());
        }

        Comparator<ProcurementRecommendationDto.LifecycleItem> comp = switch (sortBy != null ? sortBy : "equipmentName") {
            case "roiPercent" -> Comparator.comparing(ProcurementRecommendationDto.LifecycleItem::getRoiPercent, Comparator.nullsLast(Comparator.naturalOrder()));
            case "usageCharges" -> Comparator.comparingDouble(ProcurementRecommendationDto.LifecycleItem::getUsageCharges);
            case "maintenanceCost" -> Comparator.comparingDouble(ProcurementRecommendationDto.LifecycleItem::getMaintenanceCost);
            case "downtimeMinutes" -> Comparator.comparingLong(ProcurementRecommendationDto.LifecycleItem::getDowntimeMinutes);
            default -> Comparator.comparing(ProcurementRecommendationDto.LifecycleItem::getEquipmentName, String.CASE_INSENSITIVE_ORDER);
        };
        if ("desc".equalsIgnoreCase(sortDir)) comp = comp.reversed();
        rows.sort(comp);

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, size);
        int totalElements = rows.size();
        int totalPages = totalElements == 0 ? 1 : (int) Math.ceil((double) totalElements / safeSize);
        int fromIdx = safePage * safeSize;
        List<ProcurementRecommendationDto.LifecycleItem> content = fromIdx >= totalElements
                ? Collections.emptyList()
                : rows.subList(fromIdx, Math.min(fromIdx + safeSize, totalElements));

        return ProcurementRecommendationDto.LifecyclePage.builder()
                .content(content)
                .page(safePage)
                .size(safeSize)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .build();
    }

    // ---- 6. System Monitoring & User Management ----

    @Transactional(readOnly = true)
    public ProcurementRecommendationDto.SystemMonitoringDto getSystemMonitoring(Long institutionId) {
        List<User> instUsers = userRepository.findAll().stream()
                .filter(u -> Objects.equals(institutionId, u.getInstitutionId()))
                .toList();

        List<Equipment> instEq = equipmentRepository.findAll().stream()
                .filter(e -> Objects.equals(institutionId, e.getInstitutionId()))
                .toList();

        long activeEq = instEq.stream().filter(e -> !"RETIRED".equalsIgnoreCase(e.getStatus())).count();
        long underMaint = instEq.stream().filter(e -> "UNDER_MAINTENANCE".equalsIgnoreCase(e.getStatus())).count();

        LocalDateTime sevenDaysAgo = LocalDateTime.now().minusDays(7);
        long failedDeliveries = deliveryRepository.findAll().stream()
                .filter(d -> "FAILED".equalsIgnoreCase(d.getStatus()) && d.getUpdatedAt() != null && !d.getUpdatedAt().isBefore(sevenDaysAgo))
                .count();

        Map<Long, String> deptNames = new HashMap<>();
        for (Department d : departmentRepository.findAll()) deptNames.put(d.getId(), d.getName());

        List<ProcurementRecommendationDto.PendingDeptHeadItem> pendingDeptHeads = new ArrayList<>();
        List<ProcurementRecommendationDto.InstitutionUserItem> userItems = new ArrayList<>();

        for (User u : instUsers) {
            List<String> roles = userRoleRepository.findByUserId(u.getId()).stream()
                    .map(ur -> roleRepository.findById(ur.getRoleId()))
                    .flatMap(Optional::stream)
                    .map(Role::getName)
                    .toList();
            if ("PENDING".equalsIgnoreCase(u.getMembershipStatus()) && "DEPARTMENT_HEAD".equalsIgnoreCase(u.getRequestedRole())) {
                pendingDeptHeads.add(ProcurementRecommendationDto.PendingDeptHeadItem.builder()
                        .userId(u.getId())
                        .fullName(u.getFullName())
                        .email(u.getEmail())
                        .departmentName(u.getDepartmentId() != null ? deptNames.getOrDefault(u.getDepartmentId(), "Dept #" + u.getDepartmentId()) : "—")
                        .createdAt(u.getCreatedAt() != null ? u.getCreatedAt().toString() : null)
                        .build());
            }
            boolean isAdmin = roles.contains("INSTITUTION_ADMIN") || roles.contains("SYSTEM_ADMIN");
            boolean isActive = !"DEACTIVATED".equalsIgnoreCase(u.getMembershipStatus())
                    && !"REJECTED".equalsIgnoreCase(u.getMembershipStatus());
            userItems.add(ProcurementRecommendationDto.InstitutionUserItem.builder()
                    .userId(u.getId())
                    .fullName(u.getFullName())
                    .email(u.getEmail())
                    .roles(roles)
                    .membershipStatus(u.getMembershipStatus())
                    .active(isActive)
                    .admin(isAdmin)
                    .build());
        }

        String lastSnapDate = snapshotRepository
                .findByInstitutionIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                        institutionId, LocalDate.now().minusYears(1), LocalDate.now())
                .stream()
                .map(DailyUtilizationSnapshot::getSnapshotDate)
                .max(LocalDate::compareTo)
                .map(LocalDate::toString)
                .orElse(null);

        return ProcurementRecommendationDto.SystemMonitoringDto.builder()
                .totalUsers(instUsers.size())
                .activeEquipmentCount(activeEq)
                .equipmentUnderMaintenanceCount(underMaint)
                .failedDeliveriesLast7Days(failedDeliveries)
                .pendingDeptHeadApprovalsCount(pendingDeptHeads.size())
                .lastUtilizationSnapshotDate(lastSnapDate)
                .pendingDepartmentHeads(pendingDeptHeads)
                .users(userItems)
                .build();
    }

    private String userName(Long userId) {
        if (userId == null) return "Unknown";
        return userRepository.findById(userId)
                .map(u -> (u.getFullName() != null && !u.getFullName().isBlank()) ? u.getFullName() : u.getEmail())
                .orElse("User #" + userId);
    }
}
