package com.labresource.platform.sharing.dto;

import lombok.*;
import java.math.BigDecimal;
import java.util.List;

@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class PartnershipReportDto {
    private Long institutionAId;
    private String institutionAName;
    private Long institutionBId;
    private String institutionBName;
    // A provides to B
    private Double hoursAtoB;
    private BigDecimal feesAtoB;
    // B provides to A
    private Double hoursBtoA;
    private BigDecimal feesBtoA;
    // Combined
    private Double totalHours;
    private BigDecimal balance;   // feesAtoB - feesBtoA (from A's perspective)
    private Long bookingCount;
    private Double noShowRate;
    private List<SharingTrendDto> monthlyTrends;
    private List<AgreementSummaryDto> agreements;
}
