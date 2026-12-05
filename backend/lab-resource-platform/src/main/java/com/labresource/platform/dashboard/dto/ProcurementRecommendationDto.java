package com.labresource.platform.dashboard.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;
import java.util.Map;

public class ProcurementRecommendationDto {

    @Data
    @Builder
    public static class Item {
        private String reasonCode; // HIGH_DEMAND, LOW_UTILIZATION, HIGH_MAINTENANCE
        private Long equipmentId;
        private String equipmentName;
        private String category;
        private String description;
        private Map<String, Object> metrics;
    }

    @Data
    @Builder
    public static class LifecycleItem {
        private Long equipmentId;
        private String equipmentName;
        private String assetTag;
        private Double ageYears;
        private String status;
        private String latestCalibrationState;
        private long workOrderCount;
        private long downtimeMinutes;
        private Double purchaseCost;
        private double maintenanceCost;
        private double usageCharges;
        private Double roiPercent;
    }

    @Data
    @Builder
    public static class LifecyclePage {
        private List<LifecycleItem> content;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
    }

    @Data
    @Builder
    public static class SystemMonitoringDto {
        private long totalUsers;
        private long activeEquipmentCount;
        private long equipmentUnderMaintenanceCount;
        private long failedDeliveriesLast7Days;
        private long pendingDeptHeadApprovalsCount;
        private String lastUtilizationSnapshotDate;
        private List<PendingDeptHeadItem> pendingDepartmentHeads;
        private List<InstitutionUserItem> users;
    }

    @Data
    @Builder
    public static class PendingDeptHeadItem {
        private Long userId;
        private String fullName;
        private String email;
        private String departmentName;
        private String createdAt;
    }

    @Data
    @Builder
    public static class InstitutionUserItem {
        private Long userId;
        private String fullName;
        private String email;
        private List<String> roles;
        private String membershipStatus;
        private boolean active;
        private boolean admin;
    }
}
