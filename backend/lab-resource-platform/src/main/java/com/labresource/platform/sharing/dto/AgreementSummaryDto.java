package com.labresource.platform.sharing.dto;

import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class AgreementSummaryDto {
    private Long agreementId;
    private Long equipmentId;
    private String equipmentName;
    private Long ownerInstitutionId;
    private String ownerInstitutionName;
    private Long partnerInstitutionId;
    private String partnerInstitutionName;
    private LocalDate startDate;
    private LocalDate endDate;
    private String status;
    private BigDecimal feePerHour;
}
