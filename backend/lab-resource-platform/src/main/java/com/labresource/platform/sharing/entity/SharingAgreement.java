package com.labresource.platform.sharing.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "sharing_agreements")
public class SharingAgreement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id")
    private Long requestId;

    @Column(name = "owner_institution_id", nullable = false)
    private Long ownerInstitutionId;

    @Column(name = "partner_institution_id", nullable = false)
    private Long partnerInstitutionId;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(name = "agreement_start_date", nullable = false)
    private LocalDate agreementStartDate;

    @Column(name = "agreement_end_date", nullable = false)
    private LocalDate agreementEndDate;

    @Column(name = "allowed_hours", length = 50)
    private String allowedHours;

    @Column(name = "fee_per_hour", nullable = false, precision = 10, scale = 2)
    private BigDecimal feePerHour = BigDecimal.ZERO;

    @Column(length = 30)
    private String status = "ACTIVE";

    @Column(name = "approved_by_user_id")
    private Long approvedByUserId;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "revoked_by_user_id")
    private Long revokedByUserId;

    @Column(name = "revoked_at")
    private LocalDateTime revokedAt;

    @Column(name = "revocation_reason", length = 500)
    private String revocationReason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
