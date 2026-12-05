package com.labresource.platform.sharing.dto;

import lombok.*;
import java.math.BigDecimal;

@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class SharingTrendDto {
    private String period;      // "2026-W48" for weekly, "2026-11" for monthly
    private String periodLabel; // "Week 48", "Nov 2026"
    private Double hoursProvided;
    private Double hoursUsed;
    private BigDecimal feesEarned;
    private BigDecimal feesOwed;
    private Long bookingsCount;
}
