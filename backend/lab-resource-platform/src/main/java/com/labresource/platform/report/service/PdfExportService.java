package com.labresource.platform.report.service;

import com.labresource.platform.billing.dto.InvoiceDto;
import com.labresource.platform.billing.dto.UsageChargeDto;
import com.labresource.platform.report.dto.ReportDto;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class PdfExportService {

    public byte[] exportReportPdf(ReportDto.Preview report) {
        List<String> lines = new ArrayList<>();
        lines.add(report.getTitle());
        lines.add("Generated: " + report.getGeneratedAt());
        if (report.getAppliedFilters() != null && !report.getAppliedFilters().isEmpty()) {
            lines.add("Filters: " + report.getAppliedFilters());
        }
        lines.add("");

        for (ReportDto.ReportTable table : report.getTables()) {
            lines.add("=== " + table.getTitle() + " ===");
            lines.add(String.join(" | ", table.getColumns()));
            lines.add("-".repeat(80));
            for (List<Object> row : table.getRows()) {
                lines.add(String.join(" | ", row.stream().map(v -> v != null ? v.toString() : "—").toList()));
            }
            if (table.getTotals() != null && !table.getTotals().isEmpty()) {
                lines.add("Totals: " + table.getTotals());
            }
            lines.add("");
        }
        return renderLinesToPdf(lines);
    }

    public byte[] exportInvoicePdf(InvoiceDto invoice) {
        List<String> lines = new ArrayList<>();
        lines.add("INVOICE: " + invoice.getInvoiceNumber());
        lines.add("Type: " + invoice.getInvoiceType() + " | Status: " + invoice.getStatus()
                + (Boolean.TRUE.equals(invoice.getOverdue()) ? " (OVERDUE)" : ""));
        lines.add("Issuer: " + invoice.getIssuingInstitutionName());
        lines.add("Recipient: " + (invoice.getRecipientInstitutionName() != null
                ? invoice.getRecipientInstitutionName()
                : invoice.getRecipientDepartmentName()));
        lines.add("Period: " + invoice.getPeriodStart() + " to " + invoice.getPeriodEnd());
        lines.add("Due Date: " + invoice.getDueDate());
        lines.add("");
        lines.add("Equipment | User | Minutes | Rate | Amount");
        lines.add("-".repeat(80));
        if (invoice.getCharges() != null) {
            for (UsageChargeDto c : invoice.getCharges()) {
                lines.add(c.getEquipmentName() + " | " + c.getUserName() + " | "
                        + c.getActualMinutes() + "m | $" + c.getHourlyRateSnapshot() + " | $" + c.getAmount());
            }
        }
        lines.add("");
        lines.add("Subtotal: $" + invoice.getSubtotal());
        lines.add("Tax (" + invoice.getTaxRatePercent() + "%): $" + invoice.getTaxAmount());
        lines.add("Total: $" + invoice.getTotalAmount());
        return renderLinesToPdf(lines);
    }

    private byte[] renderLinesToPdf(List<String> allLines) {
        int linesPerPage = 44;
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < allLines.size(); i += linesPerPage) {
            pages.add(allLines.subList(i, Math.min(i + linesPerPage, allLines.size())));
        }
        if (pages.isEmpty()) pages.add(List.of("Empty Report"));

        List<String> objects = new ArrayList<>();
        // 1: Catalog, 2: Pages, 3: Font
        objects.add("1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n");
        StringBuilder kids = new StringBuilder();
        int firstPageObj = 4;
        for (int p = 0; p < pages.size(); p++) {
            kids.append(firstPageObj + p * 2).append(" 0 R ");
        }
        objects.add("2 0 obj << /Type /Pages /Kids [ " + kids + "] /Count " + pages.size() + " >> endobj\n");
        objects.add("3 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Courier >> endobj\n");

        for (int p = 0; p < pages.size(); p++) {
            int pageObjId = firstPageObj + p * 2;
            int contentObjId = pageObjId + 1;
            objects.add(pageObjId + " 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
                    + "/Resources << /Font << /F1 3 0 R >> >> /Contents " + contentObjId + " 0 R >> endobj\n");

            StringBuilder stream = new StringBuilder("BT /F1 9 Tf 36 756 Td 14 TL\n");
            for (String line : pages.get(p)) {
                String safe = sanitizeAscii(line);
                if (safe.length() > 95) safe = safe.substring(0, 95);
                stream.append("(").append(escapePdf(safe)).append(") Tj T*\n");
            }
            stream.append("0 -14 Td (Page ").append(p + 1).append(" of ").append(pages.size()).append(") Tj ET\n");
            byte[] streamBytes = stream.toString().getBytes(StandardCharsets.US_ASCII);
            objects.add(contentObjId + " 0 obj << /Length " + streamBytes.length + " >> stream\n"
                    + stream + "endstream endobj\n");
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeAscii(out, "%PDF-1.4\n");
        List<Integer> offsets = new ArrayList<>();
        for (String obj : objects) {
            offsets.add(out.size());
            writeAscii(out, obj);
        }
        int xrefPos = out.size();
        writeAscii(out, "xref\n0 " + (objects.size() + 1) + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int offset : offsets) {
            writeAscii(out, String.format("%010d 00000 n \n", offset));
        }
        writeAscii(out, "trailer << /Size " + (objects.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xrefPos + "\n%%EOF");
        return out.toByteArray();
    }

    private void writeAscii(ByteArrayOutputStream out, String s) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        out.write(b, 0, b.length);
    }

    private String sanitizeAscii(String s) {
        return s == null ? "" : s.replaceAll("[^\\x20-\\x7E]", " ");
    }

    private String escapePdf(String s) {
        return s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }
}
