package com.labresource.platform.booking.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingApprovalResponseDto {
    private Long id;
    private Long equipmentId;
    private String equipmentName;
    private String assetTag;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String purpose;
    private String requesterName;
    private String requesterEmail;
    private Long userId;
    private String recurrenceId;
    private Integer occurrenceCount;
    private String status;
}

