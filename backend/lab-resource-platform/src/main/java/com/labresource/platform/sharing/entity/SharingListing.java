package com.labresource.platform.sharing.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "sharing_listings")
public class SharingListing {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(name = "owner_institution_id", nullable = false)
    private Long ownerInstitutionId;

    @Column(name = "fee_per_hour", nullable = false, precision = 10, scale = 2)
    private BigDecimal feePerHour = BigDecimal.ZERO;

    @Column(name = "external_share_percentage", precision = 5, scale = 2)
    private BigDecimal externalSharePercentage = BigDecimal.ZERO;

    @Column(name = "minimum_notice_hours")
    private Integer minimumNoticeHours = 0;

    @Column(name = "maximum_booking_hours")
    private Integer maximumBookingHours = 24;

    @Column(name = "sharing_terms", length = 1000)
    private String sharingTerms;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();
}
