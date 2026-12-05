package com.labresource.platform.maintenance.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class MaintenanceRequestDto {
    private Long id;
    private Long equipmentId;
    private String equipmentName;
    private String assetTag;
    private Long institutionId;
    private Long requestedBy;
    private String requesterName;
    private String title;
    private String description;
    private String priority;
    private String status;
    private Long reviewedBy;
    private String reviewerName;
    private LocalDateTime reviewedAt;
    private String reviewRemarks;
    private Long workOrderId;
    private LocalDateTime createdAt;
}

