package com.labresource.platform.report.service;

import com.labresource.platform.billing.dto.InvoiceDto;
import com.labresource.platform.report.dto.ReportDto;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ReportExportServiceTests {

    private final PdfExportService pdfExportService = new PdfExportService();
    private final ExcelExportService excelExportService = new ExcelExportService();

    @Test
    void generatesValidPdfForReportAndInvoice() {
        ReportDto.Preview preview = ReportDto.Preview.builder()
                .type("UTILIZATION")
                .title("Utilization Report")
                .generatedAt(LocalDateTime.now())
                .appliedFilters(Map.of("start", "2026-10-01", "end", "2026-10-31"))
                .tables(List.of(ReportDto.ReportTable.builder()
                        .sheetName("Utilization")
                        .title("Equipment Utilization")
                        .columns(List.of("Equipment", "Used Hours"))
                        .rows(List.of(List.of("Spectrometer", 42.5)))
                        .totals(Map.of("Total Used Hours", 42.5))
                        .build()))
                .build();

        byte[] reportPdf = pdfExportService.exportReportPdf(preview);
        assertTrue(new String(reportPdf, 0, 8, StandardCharsets.US_ASCII).startsWith("%PDF-1.4"));

        InvoiceDto inv = InvoiceDto.builder()
                .invoiceNumber("INV-2026-000001")
                .invoiceType("INTER_INSTITUTION")
                .status("ISSUED")
                .issuingInstitutionName("Inst A")
                .recipientInstitutionName("Inst B")
                .periodStart(LocalDate.now().minusDays(30))
                .periodEnd(LocalDate.now())
                .dueDate(LocalDate.now().plusDays(30))
                .subtotal(new BigDecimal("100.00"))
                .taxRatePercent(new BigDecimal("10.00"))
                .taxAmount(new BigDecimal("10.00"))
                .totalAmount(new BigDecimal("110.00"))
                .charges(List.of())
                .build();

        byte[] invPdf = pdfExportService.exportInvoicePdf(inv);
        assertTrue(new String(invPdf, 0, 8, StandardCharsets.US_ASCII).startsWith("%PDF-1.4"));
    }

    @Test
    void streamsValidXlsxZipArchive() throws Exception {
        ReportDto.Preview preview = ReportDto.Preview.builder()
                .type("UTILIZATION")
                .title("Utilization Report")
                .generatedAt(LocalDateTime.now())
                .appliedFilters(Map.of("start", "2026-10-01", "end", "2026-10-31"))
                .tables(List.of(ReportDto.ReportTable.builder()
                        .sheetName("Utilization")
                        .title("Equipment Utilization")
                        .columns(List.of("Equipment", "Used Hours"))
                        .rows(List.of(List.of("Spectrometer", 42.5)))
                        .totals(Map.of("Total Used Hours", 42.5))
                        .build()))
                .build();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        excelExportService.streamReportXlsx(preview, out);
        byte[] bytes = out.toByteArray();
        assertTrue(bytes.length > 100);
        assertEquals('P', (char) bytes[0]);
        assertEquals('K', (char) bytes[1]);
    }
}
