package com.labresource.platform.sharing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SharedScheduleResponseDto {
    private Long equipmentId;
    private String equipmentName;

    private Long weeklyShareLimitMinutes;
    private Long weeklyExternalMinutesUsed;
    private BigDecimal weeklySharePercentage;
    private BigDecimal percentageUsed;

    private String allowedBookingWindows; // e.g. "09:00-17:00" if active agreement exists

    private List<SharedSlotDto> slots;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SharedSlotDto {
        private Long bookingId;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private String status; // CONFIRMED, IN_USE, HELD, PENDING_APPROVAL
        private boolean isExternal;
        private String partnerInstitutionName; // Populated ONLY for owner managers/admins
    }
}

