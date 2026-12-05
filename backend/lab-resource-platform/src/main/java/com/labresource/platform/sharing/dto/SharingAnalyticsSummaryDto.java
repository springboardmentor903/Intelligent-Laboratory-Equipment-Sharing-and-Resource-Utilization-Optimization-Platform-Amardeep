package com.labresource.platform.sharing.dto;

import lombok.*;
import java.math.BigDecimal;

@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class SharingAnalyticsSummaryDto {
    private Long institutionId;
    private String institutionName;
    // Hours (actual utilization records)
    private Double hoursProvided;       // hours this institution provided to others
    private Double hoursUsed;           // hours this institution used from others
    // Fees
    private BigDecimal feesEarned;      // fees earned from providing equipment
    private BigDecimal feesOwed;        // fees owed for using external equipment
    private BigDecimal expectedFees;    // estimated (not yet completed) fees
    // Booking stats
    private Long bookingsUnderAgreements;
    private Double noShowRate;
    // Agreement stats
    private Long activeAgreements;
    private Long partnerCount;
    private Long agreementsExpiringSoon; // next 30 days
    // Share metrics
    private Double externalSharePercent; // external usage / total usage
}
