package com.labresource.platform.maintenance.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class WorkOrderDto {
    private Long id;
    private String workOrderNumber;
    private Long equipmentId;
    private String equipmentName;
    private String assetTag;
    private Long institutionId;
    private String type;
    private String status;
    private String priority;
    private String title;
    private String description;
    private Long requestId;
    private Long scheduleId;
    private Long assignedTechnicianId;
    private String assignedTechnicianName;
    private Long createdBy;
    private String createdByName;
    private LocalDate scheduledDate;
    private LocalDateTime expectedEndTime;
    private LocalDateTime downtimeStart;
    private LocalDateTime downtimeEnd;
    private Long downtimeMinutes;
    private String resolutionNotes;
    private BigDecimal cost;
    private String cancellationReason;
    private Boolean overdue;
    private Long calibrationRecordId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<ServiceLogDto> serviceLogs;

    @Data
    @Builder
    public static class ServiceLogDto {
        private Long id;
        private Long actorId;
        private String actorName;
        private String action;
        private String previousStatus;
        private String newStatus;
        private String notes;
        private LocalDateTime createdAt;
    }
}

