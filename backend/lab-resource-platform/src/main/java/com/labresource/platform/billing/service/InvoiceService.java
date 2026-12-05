package com.labresource.platform.billing.service;

import com.labresource.platform.billing.dto.InvoiceDto;
import com.labresource.platform.billing.entity.Invoice;
import com.labresource.platform.billing.entity.UsageCharge;
import com.labresource.platform.billing.repository.InvoiceRepository;
import com.labresource.platform.billing.repository.UsageChargeRepository;
import com.labresource.platform.institution.entity.Department;
import com.labresource.platform.institution.entity.Institution;
import com.labresource.platform.institution.repository.DepartmentRepository;
import com.labresource.platform.institution.repository.InstitutionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final UsageChargeRepository chargeRepository;
    private final UsageChargeService usageChargeService;
    private final InstitutionRepository institutionRepository;
    private final DepartmentRepository departmentRepository;
    private final BigDecimal taxRatePercent;
    private final int invoiceDueDays;

    public InvoiceService(
            InvoiceRepository invoiceRepository,
            UsageChargeRepository chargeRepository,
            UsageChargeService usageChargeService,
            InstitutionRepository institutionRepository,
            DepartmentRepository departmentRepository,
            @Value("${app.billing.tax-rate-percent:10.00}") BigDecimal taxRatePercent,
            @Value("${app.billing.invoice-due-days:30}") int invoiceDueDays) {
        this.invoiceRepository = invoiceRepository;
        this.chargeRepository = chargeRepository;
        this.usageChargeService = usageChargeService;
        this.institutionRepository = institutionRepository;
        this.departmentRepository = departmentRepository;
        this.taxRatePercent = taxRatePercent != null ? taxRatePercent : new BigDecimal("10.00");
        this.invoiceDueDays = invoiceDueDays > 0 ? invoiceDueDays : 30;
    }

    @Transactional
    public List<InvoiceDto> generateDraftInvoices(
            Long issuingInstitutionId,
            String invoiceType,
            LocalDate periodStart,
            LocalDate periodEnd,
            Long targetId,
            Long actorId) {
        if (periodStart == null || periodEnd == null || periodEnd.isBefore(periodStart)) {
            throw new IllegalArgumentException("Valid periodStart and periodEnd are required");
        }
        String type = invoiceType != null ? invoiceType.trim().toUpperCase(Locale.ROOT) : "INTER_INSTITUTION";
        if (!"INTER_INSTITUTION".equals(type) && !"DEPARTMENT_CHARGEBACK".equals(type)) {
            throw new IllegalArgumentException("invoiceType must be INTER_INSTITUTION or DEPARTMENT_CHARGEBACK");
        }

        LocalDateTime startDt = periodStart.atStartOfDay();
        LocalDateTime endDt = periodEnd.plusDays(1).atStartOfDay();

        List<UsageCharge> pending = chargeRepository.findByEquipmentInstitutionIdOrderByUsageDateDesc(issuingInstitutionId).stream()
                .filter(c -> "PENDING".equalsIgnoreCase(c.getStatus()) && c.getInvoiceId() == null)
                .filter(c -> !"UNASSIGNED".equalsIgnoreCase(c.getChargeType()))
                .filter(c -> !c.getUsageDate().isBefore(startDt) && c.getUsageDate().isBefore(endDt))
                .toList();

        Map<Long, List<UsageCharge>> grouped = new LinkedHashMap<>();
        if ("INTER_INSTITUTION".equals(type)) {
            for (UsageCharge c : pending) {
                if (!"EXTERNAL".equalsIgnoreCase(c.getChargeType()) || c.getUserInstitutionId() == null) continue;
                if (targetId != null && !Objects.equals(targetId, c.getUserInstitutionId())) continue;
                grouped.computeIfAbsent(c.getUserInstitutionId(), k -> new ArrayList<>()).add(c);
            }
        } else {
            for (UsageCharge c : pending) {
                if (!"INTERNAL".equalsIgnoreCase(c.getChargeType()) || c.getDepartmentId() == null) continue;
                if (targetId != null && !Objects.equals(targetId, c.getDepartmentId())) continue;
                grouped.computeIfAbsent(c.getDepartmentId(), k -> new ArrayList<>()).add(c);
            }
        }

        if (grouped.isEmpty()) {
            throw new IllegalStateException("No eligible pending charges found for the selected period and type");
        }

        List<InvoiceDto> created = new ArrayList<>();
        int year = LocalDate.now().getYear();
        String prefix = "INV-" + year + "-";

        for (Map.Entry<Long, List<UsageCharge>> entry : grouped.entrySet()) {
            Long recipientKey = entry.getKey();
            List<UsageCharge> charges = entry.getValue();

            // Prevent duplicate invoice generation for same recipient & overlapping exact period when active/draft exists
            boolean duplicate = invoiceRepository.findByIssuingInstitutionIdOrderByCreatedAtDesc(issuingInstitutionId).stream()
                    .filter(inv -> !"CANCELLED".equalsIgnoreCase(inv.getStatus()))
                    .filter(inv -> type.equalsIgnoreCase(inv.getInvoiceType()))
                    .filter(inv -> Objects.equals(inv.getPeriodStart(), periodStart) && Objects.equals(inv.getPeriodEnd(), periodEnd))
                    .anyMatch(inv -> "INTER_INSTITUTION".equals(type)
                            ? Objects.equals(inv.getRecipientInstitutionId(), recipientKey)
                            : Objects.equals(inv.getRecipientDepartmentId(), recipientKey));
            if (duplicate) {
                continue;
            }

            BigDecimal subtotal = charges.stream()
                    .map(UsageCharge::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add)
                    .setScale(2, RoundingMode.HALF_UP);
            BigDecimal taxAmount = subtotal.multiply(taxRatePercent)
                    .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            BigDecimal total = subtotal.add(taxAmount).setScale(2, RoundingMode.HALF_UP);

            long seq = invoiceRepository.countByInvoiceNumberStartingWith(prefix) + 1;
            String invoiceNumber = String.format("%s%06d", prefix, seq);

            Invoice inv = new Invoice();
            inv.setInvoiceNumber(invoiceNumber);
            inv.setInvoiceType(type);
            inv.setIssuingInstitutionId(issuingInstitutionId);
            if ("INTER_INSTITUTION".equals(type)) {
                inv.setRecipientInstitutionId(recipientKey);
            } else {
                inv.setRecipientDepartmentId(recipientKey);
            }
            inv.setPeriodStart(periodStart);
            inv.setPeriodEnd(periodEnd);
            inv.setSubtotal(subtotal);
            inv.setTaxRatePercent(taxRatePercent);
            inv.setTaxAmount(taxAmount);
            inv.setTotalAmount(total);
            inv.setStatus("DRAFT");
            inv.setDueDate(LocalDate.now().plusDays(invoiceDueDays));
            inv.setCreatedBy(actorId);
            inv.setCreatedAt(LocalDateTime.now());
            inv.setUpdatedAt(LocalDateTime.now());

            Invoice saved = invoiceRepository.save(inv);
            for (UsageCharge c : charges) {
                c.setInvoiceId(saved.getId());
                c.setStatus("INVOICED");
                chargeRepository.save(c);
            }
            created.add(toDto(saved, false));
        }

        if (created.isEmpty()) {
            throw new IllegalStateException("An invoice already exists for the selected recipient and period");
        }
        return created;
    }

    @Transactional(readOnly = true)
    public List<InvoiceDto> listIssuedInvoices(Long institutionId, String status) {
        return invoiceRepository.findByIssuingInstitutionIdOrderByCreatedAtDesc(institutionId).stream()
                .filter(i -> status == null || status.isBlank() || status.equalsIgnoreCase(i.getStatus()))
                .map(i -> toDto(i, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<InvoiceDto> listReceivedInvoices(Long institutionId, Long departmentId, boolean isInstAdmin, String status) {
        List<Invoice> combined = new ArrayList<>();
        if (isInstAdmin && institutionId != null) {
            combined.addAll(invoiceRepository.findByRecipientInstitutionIdOrderByCreatedAtDesc(institutionId));
            // Also show department chargeback invoices issued within this institution
            invoiceRepository.findByIssuingInstitutionIdOrderByCreatedAtDesc(institutionId).stream()
                    .filter(i -> "DEPARTMENT_CHARGEBACK".equalsIgnoreCase(i.getInvoiceType()))
                    .forEach(combined::add);
        } else if (departmentId != null) {
            combined.addAll(invoiceRepository.findByRecipientDepartmentIdOrderByCreatedAtDesc(departmentId));
        }
        return combined.stream()
                .filter(i -> !"DRAFT".equalsIgnoreCase(i.getStatus())) // Customers see issued/paid/cancelled
                .filter(i -> status == null || status.isBlank() || status.equalsIgnoreCase(i.getStatus()))
                .sorted(Comparator.comparing(Invoice::getCreatedAt).reversed())
                .map(i -> toDto(i, false))
                .toList();
    }

    @Transactional(readOnly = true)
    public InvoiceDto getInvoiceDetail(Long invoiceId, Long institutionId, Long departmentId, boolean isInstAdmin) {
        Invoice inv = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + invoiceId));

        boolean canView = isInstAdmin && (Objects.equals(inv.getIssuingInstitutionId(), institutionId)
                || Objects.equals(inv.getRecipientInstitutionId(), institutionId));
        if (!canView && departmentId != null && Objects.equals(inv.getRecipientDepartmentId(), departmentId)) {
            canView = true;
        }
        if (!canView) {
            throw new SecurityException("You do not have permission to view this invoice");
        }
        return toDto(inv, true);
    }

    @Transactional
    public InvoiceDto issueInvoice(Long invoiceId, Long institutionId) {
        Invoice inv = requireIssuingInvoice(invoiceId, institutionId);
        if (!"DRAFT".equalsIgnoreCase(inv.getStatus())) {
            throw new IllegalStateException("Only DRAFT invoices can be issued");
        }
        LocalDateTime now = LocalDateTime.now();
        inv.setStatus("ISSUED");
        inv.setIssuedAt(now);
        inv.setDueDate(now.toLocalDate().plusDays(invoiceDueDays));
        inv.setUpdatedAt(now);
        return toDto(invoiceRepository.save(inv), true);
    }

    @Transactional
    public InvoiceDto markAsPaid(Long invoiceId, Long institutionId) {
        Invoice inv = requireIssuingInvoice(invoiceId, institutionId);
        if (!"ISSUED".equalsIgnoreCase(inv.getStatus())) {
            throw new IllegalStateException("Only ISSUED invoices can be marked as paid");
        }
        LocalDateTime now = LocalDateTime.now();
        inv.setStatus("PAID");
        inv.setPaidAt(now);
        inv.setUpdatedAt(now);
        Invoice saved = invoiceRepository.save(inv);

        for (UsageCharge c : chargeRepository.findByInvoiceIdOrderByUsageDateAsc(saved.getId())) {
            c.setStatus("PAID");
            chargeRepository.save(c);
        }
        return toDto(saved, true);
    }

    @Transactional
    public InvoiceDto cancelInvoice(Long invoiceId, Long institutionId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Cancellation reason is required");
        }
        Invoice inv = requireIssuingInvoice(invoiceId, institutionId);
        if ("PAID".equalsIgnoreCase(inv.getStatus()) || "CANCELLED".equalsIgnoreCase(inv.getStatus())) {
            throw new IllegalStateException("Cannot cancel an invoice that is already " + inv.getStatus());
        }
        LocalDateTime now = LocalDateTime.now();
        inv.setStatus("CANCELLED");
        inv.setCancelledAt(now);
        inv.setCancellationReason(reason.trim());
        inv.setUpdatedAt(now);
        Invoice saved = invoiceRepository.save(inv);

        for (UsageCharge c : chargeRepository.findByInvoiceIdOrderByUsageDateAsc(saved.getId())) {
            c.setInvoiceId(null);
            c.setStatus("PENDING");
            chargeRepository.save(c);
        }
        return toDto(saved, true);
    }

    private Invoice requireIssuingInvoice(Long invoiceId, Long institutionId) {
        Invoice inv = invoiceRepository.findById(invoiceId)
                .orElseThrow(() -> new IllegalArgumentException("Invoice not found: " + invoiceId));
        if (!Objects.equals(inv.getIssuingInstitutionId(), institutionId)) {
            throw new SecurityException("Only the issuing Institution Administrator can modify this invoice");
        }
        return inv;
    }

    public boolean isOverdue(Invoice inv, LocalDate today) {
        return "ISSUED".equalsIgnoreCase(inv.getStatus()) && inv.getDueDate() != null && inv.getDueDate().isBefore(today);
    }

    private InvoiceDto toDto(Invoice inv, boolean includeCharges) {
        String issuingName = institutionRepository.findById(inv.getIssuingInstitutionId())
                .map(Institution::getName).orElse("Institution #" + inv.getIssuingInstitutionId());
        String recInstName = inv.getRecipientInstitutionId() != null
                ? institutionRepository.findById(inv.getRecipientInstitutionId())
                        .map(Institution::getName).orElse("Institution #" + inv.getRecipientInstitutionId())
                : null;
        String recDeptName = inv.getRecipientDepartmentId() != null
                ? departmentRepository.findById(inv.getRecipientDepartmentId())
                        .map(Department::getName).orElse("Department #" + inv.getRecipientDepartmentId())
                : null;

        return InvoiceDto.builder()
                .id(inv.getId())
                .invoiceNumber(inv.getInvoiceNumber())
                .invoiceType(inv.getInvoiceType())
                .issuingInstitutionId(inv.getIssuingInstitutionId())
                .issuingInstitutionName(issuingName)
                .recipientInstitutionId(inv.getRecipientInstitutionId())
                .recipientInstitutionName(recInstName)
                .recipientDepartmentId(inv.getRecipientDepartmentId())
                .recipientDepartmentName(recDeptName)
                .periodStart(inv.getPeriodStart())
                .periodEnd(inv.getPeriodEnd())
                .subtotal(inv.getSubtotal())
                .taxRatePercent(inv.getTaxRatePercent())
                .taxAmount(inv.getTaxAmount())
                .totalAmount(inv.getTotalAmount())
                .status(inv.getStatus())
                .overdue(isOverdue(inv, LocalDate.now()))
                .dueDate(inv.getDueDate())
                .issuedAt(inv.getIssuedAt())
                .paidAt(inv.getPaidAt())
                .cancelledAt(inv.getCancelledAt())
                .cancellationReason(inv.getCancellationReason())
                .createdAt(inv.getCreatedAt())
                .charges(includeCharges
                        ? usageChargeService.toDtos(chargeRepository.findByInvoiceIdOrderByUsageDateAsc(inv.getId()))
                        : null)
                .build();
    }
}
