package com.labresource.platform.billing.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class FinancialSummaryDto {
    private InvoiceTotalsDto issued;
    private InvoiceTotalsDto received;
    private BigDecimal pendingChargesAmount;
    private long pendingChargesCount;

    @Data
    @Builder
    public static class InvoiceTotalsDto {
        private BigDecimal invoiced;
        private BigDecimal paid;
        private BigDecimal outstanding;
        private BigDecimal overdue;
        private long count;
    }
}
