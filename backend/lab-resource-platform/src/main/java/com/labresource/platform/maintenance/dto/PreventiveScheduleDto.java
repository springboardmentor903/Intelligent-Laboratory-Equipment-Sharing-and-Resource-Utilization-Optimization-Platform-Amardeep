package com.labresource.platform.maintenance.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
public class PreventiveScheduleDto {
    private Long id;
    private Long equipmentId;
    private String equipmentName;
    private String assetTag;
    private Long institutionId;
    private String title;
    private String description;
    private Integer repeatPeriodDays;
    private LocalDate lastCompletedDate;
    private LocalDate nextDueDate;
    private Boolean active;
    private String scheduleStatus; // OK, DUE_SOON, OVERDUE
    private Long createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

