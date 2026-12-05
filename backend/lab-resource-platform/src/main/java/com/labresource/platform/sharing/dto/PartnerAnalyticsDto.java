package com.labresource.platform.sharing.dto;

import lombok.*;
import java.math.BigDecimal;

@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class PartnerAnalyticsDto {
    private Long partnerInstitutionId;
    private String partnerInstitutionName;
    private Double hoursProvided;    // hours we provided TO this partner
    private Double hoursUsed;        // hours we used FROM this partner
    private BigDecimal feesEarned;   // fees earned FROM this partner
    private BigDecimal feesOwed;     // fees owed TO this partner
    private BigDecimal balance;      // feesEarned - feesOwed
    private Long agreementCount;
    private Long bookingCount;
}
