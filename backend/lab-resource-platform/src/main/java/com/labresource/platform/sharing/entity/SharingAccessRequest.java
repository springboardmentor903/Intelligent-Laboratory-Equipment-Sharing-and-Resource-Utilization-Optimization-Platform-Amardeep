package com.labresource.platform.sharing.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "sharing_access_requests")
public class SharingAccessRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(name = "requester_user_id", nullable = false)
    private Long requesterUserId;

    @Column(name = "requesting_institution_id", nullable = false)
    private Long requestingInstitutionId;

    @Column(length = 500)
    private String purpose;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(length = 30)
    private String status = "PENDING";

    @Column(name = "requester_reviewed_by")
    private Long requesterReviewedBy;

    @Column(name = "requester_reviewed_at")
    private LocalDateTime requesterReviewedAt;

    @Column(name = "requester_review_remarks", length = 500)
    private String requesterReviewRemarks;

    @Column(name = "final_reviewed_by")
    private Long finalReviewedBy;

    @Column(name = "final_reviewed_at")
    private LocalDateTime finalReviewedAt;

    @Column(name = "final_review_remarks", length = 500)
    private String finalReviewRemarks;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "updated_at")
    private LocalDateTime updatedAt = LocalDateTime.now();
}
