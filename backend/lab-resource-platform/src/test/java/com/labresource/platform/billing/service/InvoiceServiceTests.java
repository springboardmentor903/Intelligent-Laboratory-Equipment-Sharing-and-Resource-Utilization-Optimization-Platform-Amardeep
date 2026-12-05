package com.labresource.platform.billing.service;

import com.labresource.platform.billing.dto.InvoiceDto;
import com.labresource.platform.billing.entity.Invoice;
import com.labresource.platform.billing.entity.UsageCharge;
import com.labresource.platform.billing.repository.InvoiceRepository;
import com.labresource.platform.billing.repository.UsageChargeRepository;
import com.labresource.platform.institution.repository.DepartmentRepository;
import com.labresource.platform.institution.repository.InstitutionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceTests {

    @Mock private InvoiceRepository invoiceRepository;
    @Mock private UsageChargeRepository chargeRepository;
    @Mock private UsageChargeService usageChargeService;
    @Mock private InstitutionRepository institutionRepository;
    @Mock private DepartmentRepository departmentRepository;

    private InvoiceService service;

    @BeforeEach
    void setUp() {
        service = new InvoiceService(
                invoiceRepository, chargeRepository, usageChargeService,
                institutionRepository, departmentRepository, new BigDecimal("10.00"), 30);
    }

    @Test
    void generatesInterInstitutionDraftInvoiceAndExcludesUnassigned() {
        UsageCharge ext = new UsageCharge();
        ext.setId(1L);
        ext.setEquipmentInstitutionId(1L);
        ext.setUserInstitutionId(2L);
        ext.setChargeType("EXTERNAL");
        ext.setStatus("PENDING");
        ext.setAmount(new BigDecimal("100.00"));
        ext.setUsageDate(LocalDateTime.now().minusDays(1));

        UsageCharge unassigned = new UsageCharge();
        unassigned.setId(2L);
        unassigned.setEquipmentInstitutionId(1L);
        unassigned.setChargeType("UNASSIGNED");
        unassigned.setStatus("PENDING");
        unassigned.setAmount(new BigDecimal("50.00"));
        unassigned.setUsageDate(LocalDateTime.now().minusDays(1));

        when(chargeRepository.findByEquipmentInstitutionIdOrderByUsageDateDesc(1L)).thenReturn(List.of(ext, unassigned));
        when(invoiceRepository.findByIssuingInstitutionIdOrderByCreatedAtDesc(1L)).thenReturn(List.of());
        when(invoiceRepository.countByInvoiceNumberStartingWith(any())).thenReturn(0L);
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(inv -> {
            Invoice i = inv.getArgument(0);
            i.setId(99L);
            return i;
        });
        when(institutionRepository.findById(anyLong())).thenReturn(Optional.empty());

        List<InvoiceDto> generated = service.generateDraftInvoices(
                1L, "INTER_INSTITUTION", LocalDate.now().minusDays(7), LocalDate.now(), null, 5L);

        assertEquals(1, generated.size());
        InvoiceDto dto = generated.get(0);
        assertTrue(dto.getInvoiceNumber().startsWith("INV-" + LocalDate.now().getYear() + "-000001"));
        assertEquals(new BigDecimal("100.00"), dto.getSubtotal());
        assertEquals(new BigDecimal("10.00"), dto.getTaxAmount());
        assertEquals(new BigDecimal("110.00"), dto.getTotalAmount());
        assertEquals("INVOICED", ext.getStatus());
        assertEquals(99L, ext.getInvoiceId());
        assertNull(unassigned.getInvoiceId());
    }

    @Test
    void cancelInvoiceReleasesChargesBackToPending() {
        Invoice inv = new Invoice();
        inv.setId(50L);
        inv.setIssuingInstitutionId(1L);
        inv.setStatus("ISSUED");

        UsageCharge c = new UsageCharge();
        c.setId(1L);
        c.setInvoiceId(50L);
        c.setStatus("INVOICED");

        when(invoiceRepository.findById(50L)).thenReturn(Optional.of(inv));
        when(invoiceRepository.save(any(Invoice.class))).thenAnswer(i -> i.getArgument(0));
        when(chargeRepository.findByInvoiceIdOrderByUsageDateAsc(50L)).thenReturn(List.of(c));
        when(institutionRepository.findById(any())).thenReturn(Optional.empty());

        InvoiceDto res = service.cancelInvoice(50L, 1L, "Duplicate bill");

        assertEquals("CANCELLED", res.getStatus());
        assertNull(c.getInvoiceId());
        assertEquals("PENDING", c.getStatus());
    }
}
