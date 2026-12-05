package com.labresource.platform.report.service;

import com.labresource.platform.analytics.dto.DepartmentUtilizationSummaryDto;
import com.labresource.platform.analytics.dto.EquipmentUtilizationRateDto;
import com.labresource.platform.analytics.service.UtilizationAnalyticsService;
import com.labresource.platform.billing.dto.CostAllocationDto;
import com.labresource.platform.billing.service.CostAllocationService;
import com.labresource.platform.common.security.ResourceAccessPolicy;
import com.labresource.platform.dashboard.dto.ProcurementRecommendationDto;
import com.labresource.platform.dashboard.service.DashboardCacheService;
import com.labresource.platform.dashboard.service.DashboardService;
import com.labresource.platform.maintenance.dto.DowntimeSummaryDto;
import com.labresource.platform.maintenance.service.MaintenanceAnalyticsService;
import com.labresource.platform.report.dto.ReportDto;
import com.labresource.platform.sharing.dto.PartnerAnalyticsDto;
import com.labresource.platform.sharing.service.SharingAnalyticsService;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class ReportRegistryService {

    public static final int MAX_REPORT_ROWS = 10_000;

    private record ReportSpec(
            String type,
            String title,
            String description,
            Set<String> allowedRoles,
            List<String> supportedFilters) {}

    private static final List<ReportSpec> REGISTRY = List.of(
            new ReportSpec("UTILIZATION", "Utilization Report",
                    "Equipment utilization rates, available hours, and used hours.",
                    Set.of("INSTITUTION_ADMIN", "LAB_MANAGER", "DEPARTMENT_HEAD", "SYSTEM_ADMIN"),
                    List.of("start", "end", "departmentId")),
            new ReportSpec("DEPARTMENT_USAGE", "Department Usage Report",
                    "Department-level usage hours, utilization rates, and cost allocation.",
                    Set.of("INSTITUTION_ADMIN", "DEPARTMENT_HEAD", "SYSTEM_ADMIN"),
                    List.of("start", "end", "departmentId")),
            new ReportSpec("MAINTENANCE_DOWNTIME", "Maintenance and Downtime Report",
                    "Equipment downtime breakdown, open-hours impact, and work order counts.",
                    Set.of("INSTITUTION_ADMIN", "LAB_MANAGER", "SYSTEM_ADMIN"),
                    List.of("start", "end")),
            new ReportSpec("INTER_INSTITUTION_SHARING", "Inter-Institution Sharing Report",
                    "Partner sharing hours, fees earned, and fees paid across institutions.",
                    Set.of("INSTITUTION_ADMIN", "SYSTEM_ADMIN"),
                    List.of("start", "end")),
            new ReportSpec("PROCUREMENT_COST", "Procurement and Cost Analysis Report",
                    "Equipment usage costs, separate maintenance costs, and procurement insights.",
                    Set.of("INSTITUTION_ADMIN", "SYSTEM_ADMIN"),
                    List.of("start", "end", "departmentId"))
    );

    private final UtilizationAnalyticsService utilizationAnalyticsService;
    private final CostAllocationService costAllocationService;
    private final MaintenanceAnalyticsService maintenanceAnalyticsService;
    private final SharingAnalyticsService sharingAnalyticsService;
    private final DashboardService dashboardService;
    private final DashboardCacheService cacheService;
    private final ResourceAccessPolicy resourceAccess;
    private final UserRepository userRepository;

    public ReportRegistryService(
            UtilizationAnalyticsService utilizationAnalyticsService,
            CostAllocationService costAllocationService,
            MaintenanceAnalyticsService maintenanceAnalyticsService,
            SharingAnalyticsService sharingAnalyticsService,
            DashboardService dashboardService,
            DashboardCacheService cacheService,
            ResourceAccessPolicy resourceAccess,
            UserRepository userRepository) {
        this.utilizationAnalyticsService = utilizationAnalyticsService;
        this.costAllocationService = costAllocationService;
        this.maintenanceAnalyticsService = maintenanceAnalyticsService;
        this.sharingAnalyticsService = sharingAnalyticsService;
        this.dashboardService = dashboardService;
        this.cacheService = cacheService;
        this.resourceAccess = resourceAccess;
        this.userRepository = userRepository;
    }

    public List<ReportDto.Metadata> listAvailableReports(Authentication auth) {
        return REGISTRY.stream()
                .filter(spec -> spec.allowedRoles().stream().anyMatch(r -> resourceAccess.hasAnyRole(auth, r)))
                .map(spec -> ReportDto.Metadata.builder()
                        .type(spec.type())
                        .title(spec.title())
                        .description(spec.description())
                        .supportedFilters(spec.supportedFilters())
                        .build())
                .toList();
    }

    @Transactional(readOnly = true)
    public ReportDto.Preview getPreview(
            String rawType, Long requestedInstitutionId, Long requestedDeptId,
            LocalDate start, LocalDate end, Authentication auth) {
        ResolvedScope scope = authorizeAndResolve(rawType, requestedInstitutionId, requestedDeptId, start, end, auth);
        String cacheKey = "report:" + scope.spec().type() + ":" + scope.institutionId() + ":"
                + scope.departmentId() + ":" + scope.start() + ":" + scope.end();
        return cacheService.getOrCompute(cacheKey, () -> buildReport(scope));
    }

    @Transactional(readOnly = true)
    public ReportDto.Preview buildForExport(
            String rawType, Long requestedInstitutionId, Long requestedDeptId,
            LocalDate start, LocalDate end, Authentication auth) {
        ResolvedScope scope = authorizeAndResolve(rawType, requestedInstitutionId, requestedDeptId, start, end, auth);
        // Never cache exported files
        return buildReport(scope);
    }

    private ResolvedScope authorizeAndResolve(
            String rawType, Long requestedInstitutionId, Long requestedDeptId,
            LocalDate start, LocalDate end, Authentication auth) {
        String type = rawType != null ? rawType.trim().toUpperCase(Locale.ROOT) : "";
        ReportSpec spec = REGISTRY.stream()
                .filter(s -> s.type().equals(type))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown report type: " + rawType));

        boolean permitted = spec.allowedRoles().stream().anyMatch(r -> resourceAccess.hasAnyRole(auth, r));
        if (!permitted) {
            throw new AccessDeniedException("You do not have permission to access report: " + type);
        }

        Long institutionId = resourceAccess.scopedInstitutionId(requestedInstitutionId, auth);
        if (institutionId == null) {
            throw new IllegalArgumentException("Institution ID is required");
        }

        Long deptId = requestedDeptId;
        boolean isDeptHeadOnly = resourceAccess.hasAnyRole(auth, "DEPARTMENT_HEAD")
                && !resourceAccess.hasAnyRole(auth, "INSTITUTION_ADMIN", "LAB_MANAGER", "SYSTEM_ADMIN");
        if (isDeptHeadOnly) {
            User u = userRepository.findById(resourceAccess.currentUserId(auth)).orElse(null);
            if (u == null || u.getDepartmentId() == null) {
                throw new AccessDeniedException("Department Head must belong to a department");
            }
            deptId = u.getDepartmentId();
        }

        LocalDate safeEnd = end != null ? end : LocalDate.now();
        LocalDate safeStart = start != null ? start : safeEnd.minusDays(30);
        if (safeEnd.isBefore(safeStart)) {
            throw new IllegalArgumentException("End date cannot be before start date");
        }

        return new ResolvedScope(spec, institutionId, deptId, safeStart, safeEnd);
    }

    private ReportDto.Preview buildReport(ResolvedScope scope) {
        LocalDateTime startDt = scope.start().atStartOfDay();
        LocalDateTime endDt = scope.end().plusDays(1).atStartOfDay();

        Map<String, String> filters = new LinkedHashMap<>();
        filters.put("institutionId", String.valueOf(scope.institutionId()));
        if (scope.departmentId() != null) filters.put("departmentId", String.valueOf(scope.departmentId()));
        filters.put("start", scope.start().toString());
        filters.put("end", scope.end().toString());

        List<ReportDto.ReportTable> tables = new ArrayList<>();
        List<ReportDto.ChartPoint> chart = new ArrayList<>();

        switch (scope.spec().type()) {
            case "UTILIZATION" -> {
                List<EquipmentUtilizationRateDto> rates = utilizationAnalyticsService
                        .getEquipmentUtilizationRates(scope.institutionId(), scope.departmentId(), startDt, endDt, null);
                List<List<Object>> rows = new ArrayList<>();
                double totalUsed = 0;
                double totalAvail = 0;
                for (EquipmentUtilizationRateDto r : rates) {
                    double usedHrs = r.getActualUsageHours() != null ? r.getActualUsageHours() : 0.0;
                    double availHrs = r.getTotalCapacityHours() != null ? r.getTotalCapacityHours() : 0.0;
                    double utilPct = r.getUtilizationRate() != null ? r.getUtilizationRate() : 0.0;
                    totalUsed += usedHrs;
                    totalAvail += availHrs;
                    rows.add(List.of(r.getEquipmentName(), r.getDepartmentName() != null ? r.getDepartmentName() : "General",
                            usedHrs, availHrs, utilPct));
                    if (chart.size() < 12) {
                        chart.add(ReportDto.ChartPoint.builder().label(r.getEquipmentName()).value(utilPct).build());
                    }
                }
                tables.add(ReportDto.ReportTable.builder()
                        .sheetName("Utilization")
                        .title("Equipment Utilization")
                        .columns(List.of("Equipment", "Department", "Used Hours", "Available Hours", "Utilization %"))
                        .rows(rows)
                        .totals(Map.of("Total Used Hours", Math.round(totalUsed * 100.0) / 100.0,
                                "Total Available Hours", Math.round(totalAvail * 100.0) / 100.0))
                        .build());
            }
            case "DEPARTMENT_USAGE" -> {
                List<DepartmentUtilizationSummaryDto> depts = utilizationAnalyticsService
                        .getDepartmentUtilization(scope.institutionId(), startDt, endDt, null).stream()
                        .filter(d -> scope.departmentId() == null || Objects.equals(scope.departmentId(), d.getDepartmentId()))
                        .toList();
                CostAllocationDto.DepartmentAllocationResponseDto alloc = costAllocationService
                        .getDepartmentAllocation(scope.institutionId(), scope.departmentId(), scope.start(), scope.end());
                Map<Long, CostAllocationDto.DepartmentAllocationItemDto> allocMap = new HashMap<>();
                for (var item : alloc.getItems()) allocMap.put(item.getDepartmentId(), item);

                List<List<Object>> rows = new ArrayList<>();
                BigDecimal totalCost = BigDecimal.ZERO;
                for (DepartmentUtilizationSummaryDto d : depts) {
                    var a = allocMap.get(d.getDepartmentId());
                    BigDecimal cost = a != null ? a.getTotalCost() : BigDecimal.ZERO;
                    totalCost = totalCost.add(cost);
                    double usedHrs = d.getActualUsageHours() != null ? d.getActualUsageHours() : 0.0;
                    double avgPct = d.getAverageUtilizationRate() != null ? d.getAverageUtilizationRate() : 0.0;
                    rows.add(List.of(d.getDepartmentName(), d.getEquipmentCount(), usedHrs, avgPct, cost));
                    chart.add(ReportDto.ChartPoint.builder().label(d.getDepartmentName()).value(usedHrs).secondaryValue(cost.doubleValue()).build());
                }
                tables.add(ReportDto.ReportTable.builder()
                        .sheetName("Department Usage")
                        .title("Department Usage & Cost")
                        .columns(List.of("Department", "Equipment Count", "Used Hours", "Avg Utilization %", "Total Usage Cost ($)"))
                        .rows(rows)
                        .totals(Map.of("Total Usage Cost", totalCost, "Unallocated Cost", alloc.getUnallocatedCost()))
                        .build());
            }
            case "MAINTENANCE_DOWNTIME" -> {
                DowntimeSummaryDto dt = maintenanceAnalyticsService.getDowntimeSummary(
                        "INSTITUTION", null, scope.institutionId(), startDt, endDt);
                List<List<Object>> rows = new ArrayList<>();
                for (var eq : dt.getEquipmentBreakdown()) {
                    rows.add(List.of(eq.getEquipmentName(), eq.getAssetTag() != null ? eq.getAssetTag() : "—",
                            eq.getWorkOrderCount(), eq.getRawDowntimeMinutes(), eq.getOpenHoursDowntimeMinutes(), eq.getOpenHoursLostPercent()));
                    if (chart.size() < 12) {
                        chart.add(ReportDto.ChartPoint.builder().label(eq.getEquipmentName()).value(eq.getRawDowntimeMinutes()).build());
                    }
                }
                tables.add(ReportDto.ReportTable.builder()
                        .sheetName("Downtime")
                        .title("Maintenance & Downtime Summary")
                        .columns(List.of("Equipment", "Asset Tag", "Work Orders", "Raw Downtime (min)", "Open-Hours Downtime (min)", "% Open Hours Lost"))
                        .rows(rows)
                        .totals(Map.of("Total Work Orders", dt.getWorkOrderCount(),
                                "Total Raw Downtime (min)", dt.getTotalRawDowntimeMinutes(),
                                "Total Open-Hours Downtime (min)", dt.getTotalOpenHoursDowntimeMinutes()))
                        .build());
            }
            case "INTER_INSTITUTION_SHARING" -> {
                List<PartnerAnalyticsDto> partners = sharingAnalyticsService.getPartnerAnalytics(
                        scope.institutionId(), startDt, endDt, "totalFees", "desc", 0, 500);
                List<List<Object>> rows = new ArrayList<>();
                BigDecimal earned = BigDecimal.ZERO;
                BigDecimal paid = BigDecimal.ZERO;
                for (PartnerAnalyticsDto p : partners) {
                    BigDecimal e = p.getFeesEarned() != null ? p.getFeesEarned() : BigDecimal.ZERO;
                    BigDecimal pd = p.getFeesOwed() != null ? p.getFeesOwed() : BigDecimal.ZERO;
                    earned = earned.add(e);
                    paid = paid.add(pd);
                    rows.add(List.of(p.getPartnerInstitutionName(),
                            p.getHoursProvided() != null ? p.getHoursProvided() : 0.0,
                            p.getHoursUsed() != null ? p.getHoursUsed() : 0.0, e, pd));
                    chart.add(ReportDto.ChartPoint.builder().label(p.getPartnerInstitutionName()).value(e.doubleValue()).secondaryValue(pd.doubleValue()).build());
                }
                tables.add(ReportDto.ReportTable.builder()
                        .sheetName("Sharing Partners")
                        .title("Inter-Institution Sharing")
                        .columns(List.of("Partner Institution", "Hours Provided", "Hours Received", "Fees Earned ($)", "Fees Paid ($)"))
                        .rows(rows)
                        .totals(Map.of("Total Fees Earned", earned, "Total Fees Paid", paid))
                        .build());
            }
            case "PROCUREMENT_COST" -> {
                List<CostAllocationDto.EquipmentCostDto> costs = costAllocationService
                        .getEquipmentCosts(scope.institutionId(), scope.departmentId(), scope.start(), scope.end());
                List<List<Object>> costRows = new ArrayList<>();
                BigDecimal totalUsage = BigDecimal.ZERO;
                BigDecimal totalMaint = BigDecimal.ZERO;
                for (var c : costs) {
                    totalUsage = totalUsage.add(c.getTotalUsageCost());
                    totalMaint = totalMaint.add(c.getMaintenanceCost());
                    costRows.add(List.of(c.getEquipmentName(), c.getDepartmentName(), c.getUsageHours(),
                            c.getTotalUsageCost(), c.getMaintenanceCost()));
                    if (chart.size() < 12) {
                        chart.add(ReportDto.ChartPoint.builder().label(c.getEquipmentName())
                                .value(c.getTotalUsageCost().doubleValue())
                                .secondaryValue(c.getMaintenanceCost().doubleValue()).build());
                    }
                }
                tables.add(ReportDto.ReportTable.builder()
                        .sheetName("Equipment Costs")
                        .title("Equipment Usage vs Maintenance Costs")
                        .columns(List.of("Equipment", "Department", "Usage Hours", "Usage Cost ($)", "Maintenance Cost ($)"))
                        .rows(costRows)
                        .totals(Map.of("Total Usage Cost", totalUsage, "Total Maintenance Cost", totalMaint))
                        .build());

                List<ProcurementRecommendationDto.Item> recs = dashboardService.getProcurementRecommendations(scope.institutionId());
                List<List<Object>> recRows = new ArrayList<>();
                for (var r : recs) {
                    recRows.add(List.of(r.getReasonCode(), r.getEquipmentName() != null ? r.getEquipmentName() : r.getCategory(), r.getDescription()));
                }
                tables.add(ReportDto.ReportTable.builder()
                        .sheetName("Recommendations")
                        .title("Procurement Recommendations")
                        .columns(List.of("Reason Code", "Target", "Description"))
                        .rows(recRows)
                        .totals(Map.of("Total Recommendations", recRows.size()))
                        .build());
            }
        }

        int totalRows = tables.stream().mapToInt(t -> t.getRows().size()).sum();
        if (totalRows > MAX_REPORT_ROWS) {
            throw new IllegalArgumentException(
                    "Report output exceeds the maximum limit of " + MAX_REPORT_ROWS + " rows (" + totalRows + "). Please narrow the filters.");
        }

        return ReportDto.Preview.builder()
                .type(scope.spec().type())
                .title(scope.spec().title())
                .generatedAt(LocalDateTime.now())
                .appliedFilters(filters)
                .tables(tables)
                .chartData(chart)
                .build();
    }

    private record ResolvedScope(ReportSpec spec, Long institutionId, Long departmentId, LocalDate start, LocalDate end) {}
}
