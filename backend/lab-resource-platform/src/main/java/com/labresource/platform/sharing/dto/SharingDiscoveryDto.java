package com.labresource.platform.sharing.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SharingDiscoveryDto {
    private Long listingId;
    private Long equipmentId;
    private String equipmentName;
    private String assetTag;
    private String category;
    private String description;
    private String location;

    private Long ownerInstitutionId;
    private String ownerInstitutionName;

    private BigDecimal feePerHour;
    private BigDecimal externalSharePercentage;
    private Integer minimumNoticeHours;
    private Integer maximumBookingHours;
    private String sharingTerms;
    private boolean active;

    // Logged-in user context
    private String userRequestStatus; // PENDING, FORWARDED, APPROVED, REJECTED, WITHDRAWN, or null
    private Long userRequestId;
    private Long activeAgreementId;
    private LocalDate agreementStartDate;
    private LocalDate agreementEndDate;
    private String allowedHours;
    private boolean hasActiveGrant;
}

