
package com.labresource.platform.booking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "bookings")
public class Booking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    @Column(length = 500)
    private String purpose;

    @Column(name = "sharing_agreement_id")
    private Long sharingAgreementId;

    @Column(name = "usage_type", length = 30)
    private String usageType = "BOOKING";

    @Column(name = "fee_per_hour", precision = 10, scale = 2)
    private BigDecimal feePerHour;

    @Column(name = "estimated_fee", precision = 10, scale = 2)
    private BigDecimal estimatedFee;

    @Column(name = "actual_fee", precision = 10, scale = 2)
    private BigDecimal actualFee;

    @Column(nullable = false, length = 30)
    private String status = "PENDING";

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Column(name = "recurrence_id")
    private Long recurrenceId;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "checked_in_at")
    private LocalDateTime checkedInAt;

    @Column(name = "checked_out_at")
    private LocalDateTime checkedOutAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
