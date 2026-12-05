package com.labresource.platform.report.controller;

import com.labresource.platform.report.dto.ReportDto;
import com.labresource.platform.report.service.ExcelExportService;
import com.labresource.platform.report.service.PdfExportService;
import com.labresource.platform.report.service.ReportRegistryService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api/reports")
@PreAuthorize("isAuthenticated()")
public class ReportController {

    private final ReportRegistryService registryService;
    private final PdfExportService pdfExportService;
    private final ExcelExportService excelExportService;

    public ReportController(
            ReportRegistryService registryService,
            PdfExportService pdfExportService,
            ExcelExportService excelExportService) {
        this.registryService = registryService;
        this.pdfExportService = pdfExportService;
        this.excelExportService = excelExportService;
    }

    @GetMapping
    public ResponseEntity<List<ReportDto.Metadata>> listReports(Authentication auth) {
        return ResponseEntity.ok(registryService.listAvailableReports(auth));
    }

    @GetMapping("/{type}")
    public ResponseEntity<ReportDto.Preview> previewReport(
            @PathVariable String type,
            @RequestParam(required = false) Long institutionId,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            Authentication auth) {
        return ResponseEntity.ok(registryService.getPreview(type, institutionId, departmentId, start, end, auth));
    }

    @GetMapping("/{type}/export")
    public void exportReport(
            @PathVariable String type,
            @RequestParam(defaultValue = "pdf") String format,
            @RequestParam(required = false) Long institutionId,
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            Authentication auth,
            HttpServletResponse response) throws IOException {
        ReportDto.Preview report = registryService.buildForExport(type, institutionId, departmentId, start, end, auth);
        String fmt = format.trim().toLowerCase(Locale.ROOT);
        String scopeLabel = report.getAppliedFilters().getOrDefault("departmentId",
                "inst-" + report.getAppliedFilters().getOrDefault("institutionId", "all"));
        String periodLabel = report.getAppliedFilters().get("start") + "_to_" + report.getAppliedFilters().get("end");
        String safeType = report.getType().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");

        if ("pdf".equals(fmt)) {
            byte[] bytes = pdfExportService.exportReportPdf(report);
            String filename = safeType + "_" + scopeLabel + "_" + periodLabel + ".pdf";
            response.setContentType(MediaType.APPLICATION_PDF_VALUE);
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"");
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.getOutputStream().write(bytes);
        } else if ("xlsx".equals(fmt)) {
            String filename = safeType + "_" + scopeLabel + "_" + periodLabel + ".xlsx";
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"");
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            excelExportService.streamReportXlsx(report, response.getOutputStream());
        } else {
            throw new IllegalArgumentException("Unsupported export format: " + format + ". Use pdf or xlsx.");
        }
    }
}
