package com.labresource.platform.booking.entity;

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
@Table(name = "recurrence_rules")
public class RecurrenceRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 10)
    private String frequency; // DAILY, WEEKLY, MONTHLY

    @Column(name = "interval_count", nullable = false)
    private Integer intervalCount = 1;

    @Column(name = "days_of_week", length = 30)
    private String daysOfWeek;

    @Column(name = "until_date", nullable = false)
    private LocalDate untilDate;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}
