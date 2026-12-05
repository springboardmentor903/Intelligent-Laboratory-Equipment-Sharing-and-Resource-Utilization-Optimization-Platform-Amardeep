package com.labresource.platform.billing.controller;

import com.labresource.platform.billing.dto.*;
import com.labresource.platform.billing.service.*;
import com.labresource.platform.common.security.ResourceAccessPolicy;
import com.labresource.platform.report.service.PdfExportService;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/billing")
public class BillingController {

    private final UsageChargeService chargeService;
    private final CostAllocationService costAllocationService;
    private final BudgetService budgetService;
    private final InvoiceService invoiceService;
    private final FinancialSummaryService financialSummaryService;
    private final PdfExportService pdfExportService;
    private final ResourceAccessPolicy resourceAccess;
    private final UserRepository userRepository;

    public BillingController(
            UsageChargeService chargeService,
            CostAllocationService costAllocationService,
            BudgetService budgetService,
            InvoiceService invoiceService,
            FinancialSummaryService financialSummaryService,
            PdfExportService pdfExportService,
            ResourceAccessPolicy resourceAccess,
            UserRepository userRepository) {
        this.chargeService = chargeService;
        this.costAllocationService = costAllocationService;
        this.budgetService = budgetService;
        this.invoiceService = invoiceService;
        this.financialSummaryService = financialSummaryService;
        this.pdfExportService = pdfExportService;
        this.resourceAccess = resourceAccess;
        this.userRepository = userRepository;
    }

    private User currentUser(Authentication auth) {
        Long id = resourceAccess.currentUserId(auth);
        return userRepository.findById(id).orElse(null);
    }

    // ---- 1. Usage Charges ----

    @GetMapping("/charges/my")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<UsageChargeDto.PageResponse> getMyCharges(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication auth) {
        return ResponseEntity.ok(chargeService.getMyCharges(resourceAccess.currentUserId(auth), start, end, page, size));
    }

    @GetMapping("/charges")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN')")
    public ResponseEntity<UsageChargeDto.PageResponse> getInstitutionalCharges(
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String chargeType,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication auth) {
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        return ResponseEntity.ok(chargeService.getInstitutionalCharges(
                institutionId, departmentId, chargeType, status, start, end, page, size));
    }

    // ---- 2. Equipment Cost & Department Allocation ----

    @GetMapping("/costs/equipment")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'LAB_MANAGER', 'DEPARTMENT_HEAD')")
    public ResponseEntity<List<CostAllocationDto.EquipmentCostDto>> getEquipmentCosts(
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            Authentication auth) {
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        Long scopedDept = resolveScopedDept(departmentId, auth);
        return ResponseEntity.ok(costAllocationService.getEquipmentCosts(institutionId, scopedDept, start, end));
    }

    @GetMapping("/costs/departments")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'LAB_MANAGER', 'DEPARTMENT_HEAD')")
    public ResponseEntity<CostAllocationDto.DepartmentAllocationResponseDto> getDepartmentAllocation(
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            Authentication auth) {
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        Long scopedDept = resolveScopedDept(departmentId, auth);
        return ResponseEntity.ok(costAllocationService.getDepartmentAllocation(institutionId, scopedDept, start, end));
    }

    // ---- 3. Budgets ----

    @GetMapping("/budgets")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'DEPARTMENT_HEAD')")
    public ResponseEntity<List<DepartmentBudgetDto>> listBudgets(
            @RequestParam(required = false) Integer fiscalYear,
            @RequestParam(required = false) Long departmentId,
            Authentication auth) {
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        Long scopedDept = resolveScopedDept(departmentId, auth);
        return ResponseEntity.ok(budgetService.listBudgets(institutionId, fiscalYear, scopedDept));
    }

    @PostMapping("/budgets")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN')")
    public ResponseEntity<DepartmentBudgetDto> createBudget(@RequestBody Map<String, Object> body, Authentication auth) {
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        Long deptId = body.get("departmentId") != null ? Long.valueOf(body.get("departmentId").toString()) : null;
        Integer fiscalYear = body.get("fiscalYear") != null ? Integer.valueOf(body.get("fiscalYear").toString()) : null;
        BigDecimal allocated = body.get("allocatedAmount") != null ? new BigDecimal(body.get("allocatedAmount").toString()) : null;
        String notes = body.get("notes") != null ? body.get("notes").toString() : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(budgetService.createBudget(institutionId, deptId, fiscalYear, allocated, notes, resourceAccess.currentUserId(auth)));
    }

    @PutMapping("/budgets/{id}")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN')")
    public ResponseEntity<DepartmentBudgetDto> updateBudget(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        BigDecimal allocated = body.get("allocatedAmount") != null ? new BigDecimal(body.get("allocatedAmount").toString()) : null;
        String notes = body.get("notes") != null ? body.get("notes").toString() : null;
        return ResponseEntity.ok(budgetService.updateBudget(id, institutionId, allocated, notes));
    }

    // ---- 4. Invoices ----

    @PostMapping("/invoices/generate")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN')")
    public ResponseEntity<List<InvoiceDto>> generateInvoices(@RequestBody Map<String, Object> body, Authentication auth) {
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        String invoiceType = body.get("invoiceType") != null ? body.get("invoiceType").toString() : "INTER_INSTITUTION";
        LocalDate periodStart = body.get("periodStart") != null ? LocalDate.parse(body.get("periodStart").toString()) : null;
        LocalDate periodEnd = body.get("periodEnd") != null ? LocalDate.parse(body.get("periodEnd").toString()) : null;
        Long targetId = (body.get("targetId") != null && !body.get("targetId").toString().isBlank())
                ? Long.valueOf(body.get("targetId").toString()) : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(invoiceService.generateDraftInvoices(institutionId, invoiceType, periodStart, periodEnd, targetId, resourceAccess.currentUserId(auth)));
    }

    @GetMapping("/invoices/issued")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN')")
    public ResponseEntity<List<InvoiceDto>> listIssuedInvoices(
            @RequestParam(required = false) String status,
            Authentication auth) {
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        return ResponseEntity.ok(invoiceService.listIssuedInvoices(institutionId, status));
    }

    @GetMapping("/invoices/received")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'DEPARTMENT_HEAD')")
    public ResponseEntity<List<InvoiceDto>> listReceivedInvoices(
            @RequestParam(required = false) String status,
            Authentication auth) {
        User u = currentUser(auth);
        boolean isInstAdmin = resourceAccess.hasAnyRole(auth, "INSTITUTION_ADMIN");
        Long instId = u != null ? u.getInstitutionId() : null;
        Long deptId = u != null ? u.getDepartmentId() : null;
        return ResponseEntity.ok(invoiceService.listReceivedInvoices(instId, deptId, isInstAdmin, status));
    }

    @GetMapping("/invoices/{id}")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'DEPARTMENT_HEAD')")
    public ResponseEntity<InvoiceDto> getInvoiceDetail(@PathVariable Long id, Authentication auth) {
        User u = currentUser(auth);
        boolean isInstAdmin = resourceAccess.hasAnyRole(auth, "INSTITUTION_ADMIN");
        return ResponseEntity.ok(invoiceService.getInvoiceDetail(
                id, u != null ? u.getInstitutionId() : null, u != null ? u.getDepartmentId() : null, isInstAdmin));
    }

    @GetMapping("/invoices/{id}/pdf")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'DEPARTMENT_HEAD')")
    public ResponseEntity<byte[]> downloadInvoicePdf(@PathVariable Long id, Authentication auth) {
        User u = currentUser(auth);
        boolean isInstAdmin = resourceAccess.hasAnyRole(auth, "INSTITUTION_ADMIN");
        InvoiceDto inv = invoiceService.getInvoiceDetail(
                id, u != null ? u.getInstitutionId() : null, u != null ? u.getDepartmentId() : null, isInstAdmin);
        byte[] pdf = pdfExportService.exportInvoicePdf(inv);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + inv.getInvoiceNumber() + ".pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(pdf);
    }

    @PostMapping("/invoices/{id}/issue")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN')")
    public ResponseEntity<InvoiceDto> issueInvoice(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(invoiceService.issueInvoice(id, resourceAccess.scopedInstitutionId(null, auth)));
    }

    @PostMapping("/invoices/{id}/pay")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN')")
    public ResponseEntity<InvoiceDto> markAsPaid(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(invoiceService.markAsPaid(id, resourceAccess.scopedInstitutionId(null, auth)));
    }

    @PostMapping("/invoices/{id}/cancel")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN')")
    public ResponseEntity<InvoiceDto> cancelInvoice(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication auth) {
        return ResponseEntity.ok(invoiceService.cancelInvoice(
                id, resourceAccess.scopedInstitutionId(null, auth), body.get("reason")));
    }

    // ---- 5. Financial Summary ----

    @GetMapping("/summary")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN')")
    public ResponseEntity<FinancialSummaryDto> getFinancialSummary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            Authentication auth) {
        Long institutionId = resourceAccess.scopedInstitutionId(null, auth);
        return ResponseEntity.ok(financialSummaryService.getSummary(institutionId, start, end));
    }

    private Long resolveScopedDept(Long requestedDeptId, Authentication auth) {
        if (resourceAccess.hasAnyRole(auth, "INSTITUTION_ADMIN", "LAB_MANAGER")) {
            return requestedDeptId;
        }
        User u = currentUser(auth);
        if (u == null || u.getDepartmentId() == null) {
            throw new AccessDeniedException("Department Head must belong to a department");
        }
        return u.getDepartmentId();
    }
}
