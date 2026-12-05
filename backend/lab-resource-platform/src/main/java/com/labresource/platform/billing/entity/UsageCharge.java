package com.labresource.platform.billing.entity;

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
@Table(name = "usage_charges")
public class UsageCharge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "booking_id", nullable = false, unique = true)
    private Long bookingId;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(name = "equipment_institution_id", nullable = false)
    private Long equipmentInstitutionId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "user_institution_id")
    private Long userInstitutionId;

    @Column(name = "department_id")
    private Long departmentId;

    @Column(name = "charge_type", nullable = false, length = 20)
    private String chargeType; // INTERNAL, EXTERNAL, UNASSIGNED

    @Column(name = "actual_minutes", nullable = false)
    private Long actualMinutes;

    @Column(name = "hourly_rate_snapshot", nullable = false, precision = 10, scale = 2)
    private BigDecimal hourlyRateSnapshot;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 20)
    private String status = "PENDING"; // PENDING, INVOICED, PAID, UNBILLED

    @Column(name = "invoice_id")
    private Long invoiceId;

    @Column(name = "usage_date", nullable = false)
    private LocalDateTime usageDate;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
