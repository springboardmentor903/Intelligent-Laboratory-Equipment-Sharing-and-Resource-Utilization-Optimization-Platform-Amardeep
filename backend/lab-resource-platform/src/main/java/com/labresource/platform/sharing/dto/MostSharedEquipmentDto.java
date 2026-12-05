package com.labresource.platform.sharing.dto;

import lombok.*;
import java.math.BigDecimal;

@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class MostSharedEquipmentDto {
    private Long equipmentId;
    private String equipmentName;
    private String assetTag;
    private Long ownerInstitutionId;
    private String ownerInstitutionName;
    private Double minutesProvided;
    private Double hoursProvided;
    private BigDecimal feesEarned;
    private Double externalSharePercent;
    private Long bookingCount;
}
