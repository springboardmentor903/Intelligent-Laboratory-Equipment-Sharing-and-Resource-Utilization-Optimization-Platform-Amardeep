package com.labresource.platform.billing.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class InvoiceDto {
    private Long id;
    private String invoiceNumber;
    private String invoiceType;
    private Long issuingInstitutionId;
    private String issuingInstitutionName;
    private Long recipientInstitutionId;
    private String recipientInstitutionName;
    private Long recipientDepartmentId;
    private String recipientDepartmentName;
    private LocalDate periodStart;
    private LocalDate periodEnd;
    private BigDecimal subtotal;
    private BigDecimal taxRatePercent;
    private BigDecimal taxAmount;
    private BigDecimal totalAmount;
    private String status;
    private Boolean overdue;
    private LocalDate dueDate;
    private LocalDateTime issuedAt;
    private LocalDateTime paidAt;
    private LocalDateTime cancelledAt;
    private String cancellationReason;
    private LocalDateTime createdAt;
    private List<UsageChargeDto> charges;
}
