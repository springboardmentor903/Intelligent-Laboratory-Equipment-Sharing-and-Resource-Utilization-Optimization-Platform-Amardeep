package com.labresource.platform.sharing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UsageFeesResponseDto {
    private Long agreementId;
    private Long equipmentId;
    private String equipmentName;
    private BigDecimal feePerHour;
    private Long ownerInstitutionId;
    private String ownerInstitutionName;
    private Long partnerInstitutionId;
    private String partnerInstitutionName;
    private LocalDate agreementStartDate;
    private LocalDate agreementEndDate;

    private List<UsageFeeItemDto> items;

    // Totals
    private long totalBookedMinutes;
    private BigDecimal totalBookedHours;
    private long totalUsedMinutes;
    private BigDecimal totalUsedHours;
    private BigDecimal totalEstimatedFee;
    private BigDecimal totalActualFee;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UsageFeeItemDto {
        private Long bookingId;
        private LocalDate bookingDate;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
        private long bookedMinutes;
        private BigDecimal bookedHours;
        private Long usedMinutes;
        private BigDecimal usedHours;
        private BigDecimal feePerHour;
        private BigDecimal estimatedFee;
        private BigDecimal actualFee; // null if not completed
        private String status;
        private String purpose;
    }
}

