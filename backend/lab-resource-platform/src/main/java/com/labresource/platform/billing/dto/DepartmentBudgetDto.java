package com.labresource.platform.billing.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@Builder
public class DepartmentBudgetDto {
    private Long id;
    private Long institutionId;
    private Long departmentId;
    private String departmentName;
    private Integer fiscalYear;
    private LocalDate fiscalYearStart;
    private LocalDate fiscalYearEnd;
    private BigDecimal allocatedAmount;
    private BigDecimal spentAmount;
    private BigDecimal remainingAmount;
    private double utilizationPercent;
    private String status; // OK, WARNING, EXCEEDED, NO_BUDGET
    private String notes;
    private LocalDateTime updatedAt;
}
