package com.labresource.platform.maintenance.entity;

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
@Table(name = "work_orders")
public class WorkOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "work_order_number", nullable = false, unique = true, length = 30)
    private String workOrderNumber;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(name = "institution_id", nullable = false)
    private Long institutionId;

    @Column(nullable = false, length = 20)
    private String type; // PREVENTIVE or CORRECTIVE

    @Column(nullable = false, length = 20)
    private String status = "OPEN"; // OPEN, ASSIGNED, IN_PROGRESS, COMPLETED, CANCELLED

    @Column(nullable = false, length = 20)
    private String priority = "MEDIUM";

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 1500)
    private String description;

    @Column(name = "request_id")
    private Long requestId;

    @Column(name = "schedule_id")
    private Long scheduleId;

    @Column(name = "assigned_technician_id")
    private Long assignedTechnicianId;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "scheduled_date")
    private LocalDate scheduledDate;

    @Column(name = "expected_end_time")
    private LocalDateTime expectedEndTime;

    @Column(name = "downtime_start")
    private LocalDateTime downtimeStart;

    @Column(name = "downtime_end")
    private LocalDateTime downtimeEnd;

    @Column(name = "downtime_minutes")
    private Long downtimeMinutes;

    @Column(name = "resolution_notes", length = 1500)
    private String resolutionNotes;

    @Column(precision = 12, scale = 2)
    private BigDecimal cost;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();
}

