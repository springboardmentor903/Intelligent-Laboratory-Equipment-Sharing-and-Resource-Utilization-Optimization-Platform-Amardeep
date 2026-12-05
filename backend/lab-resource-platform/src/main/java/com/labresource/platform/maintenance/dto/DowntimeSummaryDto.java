package com.labresource.platform.maintenance.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class DowntimeSummaryDto {
    private String scope;
    private Long totalRawDowntimeMinutes;
    private Long totalOpenHoursDowntimeMinutes;
    private Long workOrderCount;
    private Double averageDowntimeMinutes;
    private Long totalAvailableMinutes;
    private Double openHoursLostPercent;
    private List<EquipmentDowntimeDto> equipmentBreakdown;

    @Data
    @Builder
    public static class EquipmentDowntimeDto {
        private Long equipmentId;
        private String equipmentName;
        private String assetTag;
        private Long rawDowntimeMinutes;
        private Long openHoursDowntimeMinutes;
        private Long workOrderCount;
        private Long availableMinutes;
        private Double openHoursLostPercent;
    }

    @Data
    @Builder
    public static class EquipmentMaintenanceHistoryDto {
        private Long workOrderId;
        private String workOrderNumber;
        private String type;
        private String title;
        private String priority;
        private Long assignedTechnicianId;
        private String assignedTechnicianName;
        private String downtimeStart;
        private String downtimeEnd;
        private Long downtimeMinutes;
        private BigDecimal cost;
        private String resolutionNotes;
    }
}

