package com.labresource.platform.billing.service;

import com.labresource.platform.billing.dto.FinancialSummaryDto;
import com.labresource.platform.billing.entity.Invoice;
import com.labresource.platform.billing.entity.UsageCharge;
import com.labresource.platform.billing.repository.InvoiceRepository;
import com.labresource.platform.billing.repository.UsageChargeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class FinancialSummaryService {

    private final InvoiceRepository invoiceRepository;
    private final UsageChargeRepository chargeRepository;
    private final InvoiceService invoiceService;

    public FinancialSummaryService(
            InvoiceRepository invoiceRepository,
            UsageChargeRepository chargeRepository,
            InvoiceService invoiceService) {
        this.invoiceRepository = invoiceRepository;
        this.chargeRepository = chargeRepository;
        this.invoiceService = invoiceService;
    }

    @Transactional(readOnly = true)
    public FinancialSummaryDto getSummary(Long institutionId, LocalDate start, LocalDate end) {
        LocalDate today = LocalDate.now();
        LocalDateTime startDt = start != null ? start.atStartOfDay() : null;
        LocalDateTime endDt = end != null ? end.plusDays(1).atStartOfDay() : null;

        List<Invoice> issuedInvoices = invoiceRepository.findByIssuingInstitutionIdOrderByCreatedAtDesc(institutionId).stream()
                .filter(i -> !"CANCELLED".equalsIgnoreCase(i.getStatus()))
                .filter(i -> start == null || !i.getPeriodEnd().isBefore(start))
                .filter(i -> end == null || !i.getPeriodStart().isAfter(end))
                .toList();

        List<Invoice> receivedInvoices = invoiceRepository.findByRecipientInstitutionIdOrderByCreatedAtDesc(institutionId).stream()
                .filter(i -> !"CANCELLED".equalsIgnoreCase(i.getStatus()) && !"DRAFT".equalsIgnoreCase(i.getStatus()))
                .filter(i -> start == null || !i.getPeriodEnd().isBefore(start))
                .filter(i -> end == null || !i.getPeriodStart().isAfter(end))
                .toList();

        List<UsageCharge> pendingCharges = chargeRepository.findByEquipmentInstitutionIdOrderByUsageDateDesc(institutionId).stream()
                .filter(c -> "PENDING".equalsIgnoreCase(c.getStatus()) && c.getInvoiceId() == null)
                .filter(c -> !"UNASSIGNED".equalsIgnoreCase(c.getChargeType()))
                .filter(c -> startDt == null || !c.getUsageDate().isBefore(startDt))
                .filter(c -> endDt == null || c.getUsageDate().isBefore(endDt))
                .toList();

        BigDecimal pendingAmt = pendingCharges.stream()
                .map(UsageCharge::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        return FinancialSummaryDto.builder()
                .issued(computeTotals(issuedInvoices, today))
                .received(computeTotals(receivedInvoices, today))
                .pendingChargesAmount(pendingAmt)
                .pendingChargesCount(pendingCharges.size())
                .build();
    }

    private FinancialSummaryDto.InvoiceTotalsDto computeTotals(List<Invoice> list, LocalDate today) {
        BigDecimal invoiced = BigDecimal.ZERO;
        BigDecimal paid = BigDecimal.ZERO;
        BigDecimal outstanding = BigDecimal.ZERO;
        BigDecimal overdue = BigDecimal.ZERO;

        for (Invoice i : list) {
            BigDecimal total = i.getTotalAmount() != null ? i.getTotalAmount() : BigDecimal.ZERO;
            if (!"DRAFT".equalsIgnoreCase(i.getStatus())) {
                invoiced = invoiced.add(total);
            }
            if ("PAID".equalsIgnoreCase(i.getStatus())) {
                paid = paid.add(total);
            } else if ("ISSUED".equalsIgnoreCase(i.getStatus())) {
                outstanding = outstanding.add(total);
                if (invoiceService.isOverdue(i, today)) {
                    overdue = overdue.add(total);
                }
            }
        }

        return FinancialSummaryDto.InvoiceTotalsDto.builder()
                .invoiced(invoiced.setScale(2, RoundingMode.HALF_UP))
                .paid(paid.setScale(2, RoundingMode.HALF_UP))
                .outstanding(outstanding.setScale(2, RoundingMode.HALF_UP))
                .overdue(overdue.setScale(2, RoundingMode.HALF_UP))
                .count(list.size())
                .build();
    }
}
