package com.labresource.platform.dashboard.dto;

import com.labresource.platform.analytics.dto.DepartmentUtilizationSummaryDto;
import com.labresource.platform.analytics.dto.IdleTimeReportDto;
import com.labresource.platform.billing.dto.DepartmentBudgetDto;
import com.labresource.platform.billing.dto.FinancialSummaryDto;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class InstitutionDashboardDto {
    private Long institutionId;
    private int periodDays;
    private double institutionUtilizationPercent;
    private double institutionTargetPercent;
    private List<DepartmentUtilizationSummaryDto> departmentUtilizations;
    private List<MonthlyTrendPoint> monthlyUtilizationTrends;
    private List<IdleTimeReportDto> idleEquipmentAlerts;
    private SharingSummary sharingSummary;
    private double crossDepartmentSharingHours;
    private List<DepartmentPairDto> topDepartmentPairs;
    private FinancialSummaryDto financialSummary;
    private List<DepartmentBudgetDto> budgets;

    @Data
    @Builder
    public static class MonthlyTrendPoint {
        private String month;
        private double utilizationPercent;
        private double usedHours;
    }

    @Data
    @Builder
    public static class SharingSummary {
        private double outgoingHours;
        private double incomingHours;
        private BigDecimal feesEarned;
        private BigDecimal feesPaid;
        private long activeAgreements;
    }

    @Data
    @Builder
    public static class DepartmentPairDto {
        private String ownerDepartment;
        private String userDepartment;
        private double hours;
    }
}
