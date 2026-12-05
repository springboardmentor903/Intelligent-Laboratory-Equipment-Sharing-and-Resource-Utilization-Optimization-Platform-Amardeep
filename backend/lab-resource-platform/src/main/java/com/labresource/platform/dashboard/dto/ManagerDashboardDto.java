package com.labresource.platform.dashboard.dto;

import com.labresource.platform.analytics.dto.HeatmapDataDto;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Data
@Builder
public class ManagerDashboardDto {
    private String scope; // INSTITUTION or DEPARTMENT
    private Long departmentId;
    private int periodDays;
    private double actualUtilizationPercent;
    private double targetUtilizationPercent;
    private double bookingAdoptionPercent;
    private double noShowRatePercent;
    private HeatmapDataDto utilizationHeatmap;
    private List<HighDemandEquipmentItem> highDemandEquipment;
    private Map<String, Long> openWorkOrdersByStatus;
    private List<UnderMaintenanceItem> equipmentUnderMaintenance;
    private long dueSoonOrOverdueSchedulesCount;
    private Map<String, Long> calibrationCountsByState;
    private List<PendingApprovalItem> pendingBookingApprovals;
    private List<DepartmentSharingRequestItem> departmentSharingRequests;

    @Data
    @Builder
    public static class HighDemandEquipmentItem {
        private Long equipmentId;
        private String name;
        private String category;
        private double bookingRatePercent;
        private long waitlistCount;
    }

    @Data
    @Builder
    public static class UnderMaintenanceItem {
        private Long equipmentId;
        private String name;
        private String assetTag;
        private Long workOrderId;
        private String workOrderNumber;
    }

    @Data
    @Builder
    public static class PendingApprovalItem {
        private Long bookingId;
        private Long equipmentId;
        private String equipmentName;
        private String requesterName;
        private String startTime;
        private String endTime;
    }

    @Data
    @Builder
    public static class DepartmentSharingRequestItem {
        private Long requestId;
        private String equipmentName;
        private String requesterName;
        private String status;
        private LocalDate startDate;
        private LocalDate endDate;
    }
}
