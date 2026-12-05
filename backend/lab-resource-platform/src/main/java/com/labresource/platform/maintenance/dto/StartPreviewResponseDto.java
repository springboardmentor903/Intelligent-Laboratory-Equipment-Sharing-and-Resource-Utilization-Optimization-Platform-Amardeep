package com.labresource.platform.maintenance.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class StartPreviewResponseDto {
    private Long workOrderId;
    private Long equipmentId;
    private String equipmentName;
    private LocalDateTime maintenanceStart;
    private LocalDateTime expectedEndTime;
    private int affectedBookingCount;
    private List<AffectedBookingDto> affectedBookings;

    @Data
    @Builder
    public static class AffectedBookingDto {
        private Long bookingId;
        private Long equipmentId;
        private String equipmentName;
        private Long userId;
        private String userName;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private String status;
    }
}

