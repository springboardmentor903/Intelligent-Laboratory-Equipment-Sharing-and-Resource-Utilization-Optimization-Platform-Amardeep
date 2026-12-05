package com.labresource.platform.maintenance.controller;

import com.labresource.platform.common.security.ResourceAccessPolicy;
import com.labresource.platform.maintenance.dto.*;
import com.labresource.platform.maintenance.service.MaintenanceAnalyticsService;
import com.labresource.platform.maintenance.service.MaintenanceRequestService;
import com.labresource.platform.maintenance.service.PreventiveScheduleService;
import com.labresource.platform.maintenance.service.WorkOrderService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/maintenance")
public class MaintenanceWorkflowController {

    private final MaintenanceRequestService requestService;
    private final WorkOrderService workOrderService;
    private final PreventiveScheduleService scheduleService;
    private final MaintenanceAnalyticsService analyticsService;
    private final ResourceAccessPolicy resourceAccess;

    public MaintenanceWorkflowController(
            MaintenanceRequestService requestService,
            WorkOrderService workOrderService,
            PreventiveScheduleService scheduleService,
            MaintenanceAnalyticsService analyticsService,
            ResourceAccessPolicy resourceAccess) {
        this.requestService = requestService;
        this.workOrderService = workOrderService;
        this.scheduleService = scheduleService;
        this.analyticsService = analyticsService;
        this.resourceAccess = resourceAccess;
    }

    private Long requireNonSysAdminInstitution(Authentication auth) {
        if (resourceAccess.isSystemAdmin(auth)) {
            throw new AccessDeniedException("System Administrators do not have maintenance access");
        }
        return resourceAccess.scopedInstitutionId(null, auth);
    }

    // ---- 1. Maintenance Requests ----

    @PostMapping("/requests")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'RESEARCHER_STUDENT', 'DEPARTMENT_HEAD', 'LAB_TECHNICIAN')")
    public ResponseEntity<MaintenanceRequestDto> submitRequest(
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        Long equipmentId = body.get("equipmentId") != null ? Long.valueOf(body.get("equipmentId").toString()) : null;
        if (!resourceAccess.canAccessEquipment(equipmentId, auth)) {
            throw new AccessDeniedException("You do not have access to this equipment");
        }
        Long userId = resourceAccess.currentUserId(auth);
        String title = body.get("title") != null ? body.get("title").toString() : null;
        String description = body.get("description") != null ? body.get("description").toString() : null;
        String priority = body.get("priority") != null ? body.get("priority").toString() : "MEDIUM";
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(requestService.submitRequest(equipmentId, userId, title, description, priority));
    }

    @GetMapping("/requests/my")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'RESEARCHER_STUDENT', 'DEPARTMENT_HEAD', 'LAB_TECHNICIAN')")
    public ResponseEntity<List<MaintenanceRequestDto>> getMyRequests(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long equipmentId,
            @RequestParam(required = false) String priority,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication auth) {
        Long userId = resourceAccess.currentUserId(auth);
        return ResponseEntity.ok(requestService.getPersonalRequests(userId, status, equipmentId, priority, page, size));
    }

    @GetMapping("/requests")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'INSTITUTION_ADMIN')")
    public ResponseEntity<List<MaintenanceRequestDto>> getInstitutionRequests(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long equipmentId,
            @RequestParam(required = false) String priority,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(requestService.getInstitutionRequests(institutionId, status, equipmentId, priority, page, size));
    }

    @PostMapping("/requests/{id}/approve")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER')")
    public ResponseEntity<MaintenanceRequestDto> approveRequest(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, String> body,
            Authentication auth) {
        Long managerId = resourceAccess.currentUserId(auth);
        Long institutionId = requireNonSysAdminInstitution(auth);
        String remarks = body != null ? body.get("remarks") : null;
        return ResponseEntity.ok(requestService.approveRequest(id, managerId, institutionId, remarks));
    }

    @PostMapping("/requests/{id}/reject")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER')")
    public ResponseEntity<MaintenanceRequestDto> rejectRequest(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication auth) {
        Long managerId = resourceAccess.currentUserId(auth);
        Long institutionId = requireNonSysAdminInstitution(auth);
        String remarks = body != null ? body.get("remarks") : null;
        return ResponseEntity.ok(requestService.rejectRequest(id, managerId, institutionId, remarks));
    }

    // ---- 2. Work Orders ----

    @GetMapping("/work-orders")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'INSTITUTION_ADMIN', 'LAB_TECHNICIAN')")
    public ResponseEntity<List<WorkOrderDto>> listWorkOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) Long equipmentId,
            @RequestParam(required = false) Long scheduleId,
            @RequestParam(defaultValue = "false") boolean assignedToMe,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        boolean isManagerOrAdmin = resourceAccess.hasAnyRole(auth, "LAB_MANAGER", "INSTITUTION_ADMIN");
        Long techFilter = (!isManagerOrAdmin || assignedToMe) ? resourceAccess.currentUserId(auth) : null;
        return ResponseEntity.ok(workOrderService.listWorkOrders(
                institutionId, techFilter, status, type, priority, equipmentId, scheduleId, sortBy, sortDir, page, size));
    }

    @GetMapping("/work-orders/{id}")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'INSTITUTION_ADMIN', 'LAB_TECHNICIAN')")
    public ResponseEntity<WorkOrderDto> getWorkOrder(@PathVariable Long id, Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        WorkOrderDto dto = workOrderService.getWorkOrder(id);
        if (!institutionId.equals(dto.getInstitutionId())) {
            throw new AccessDeniedException("Cannot access work order from another institution");
        }
        boolean isManagerOrAdmin = resourceAccess.hasAnyRole(auth, "LAB_MANAGER", "INSTITUTION_ADMIN");
        if (!isManagerOrAdmin && !resourceAccess.currentUserId(auth).equals(dto.getAssignedTechnicianId())) {
            throw new AccessDeniedException("Lab Technicians can only access their assigned work orders");
        }
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/work-orders/{id}/assign")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER')")
    public ResponseEntity<WorkOrderDto> assignTechnician(
            @PathVariable Long id,
            @RequestBody Map<String, Long> body,
            Authentication auth) {
        Long managerId = resourceAccess.currentUserId(auth);
        Long institutionId = requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(workOrderService.assignTechnician(id, body.get("technicianId"), managerId, institutionId));
    }

    @GetMapping("/work-orders/{id}/start-preview")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'LAB_TECHNICIAN')")
    public ResponseEntity<StartPreviewResponseDto> previewStart(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime expectedEndTime,
            Authentication auth) {
        requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(workOrderService.previewStart(id, expectedEndTime));
    }

    @PostMapping("/work-orders/{id}/start")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'LAB_TECHNICIAN')")
    public ResponseEntity<WorkOrderDto> startWorkOrder(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication auth) {
        requireNonSysAdminInstitution(auth);
        LocalDateTime expectedEndTime = body.get("expectedEndTime") != null
                ? LocalDateTime.parse(body.get("expectedEndTime")) : null;
        boolean isManager = resourceAccess.hasAnyRole(auth, "LAB_MANAGER");
        return ResponseEntity.ok(workOrderService.startWorkOrder(id, expectedEndTime, resourceAccess.currentUserId(auth), isManager));
    }

    @PostMapping("/work-orders/{id}/extend")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'LAB_TECHNICIAN')")
    public ResponseEntity<WorkOrderDto> extendWorkOrder(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication auth) {
        requireNonSysAdminInstitution(auth);
        LocalDateTime newExpectedEndTime = body.get("expectedEndTime") != null
                ? LocalDateTime.parse(body.get("expectedEndTime")) : null;
        boolean isManager = resourceAccess.hasAnyRole(auth, "LAB_MANAGER");
        return ResponseEntity.ok(workOrderService.extendWorkOrder(id, newExpectedEndTime, resourceAccess.currentUserId(auth), isManager));
    }

    @PostMapping("/work-orders/{id}/complete")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'LAB_TECHNICIAN')")
    public ResponseEntity<WorkOrderDto> completeWorkOrder(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        requireNonSysAdminInstitution(auth);
        String resolutionNotes = body.get("resolutionNotes") != null ? body.get("resolutionNotes").toString() : null;
        BigDecimal cost = (body.get("cost") != null && !body.get("cost").toString().isBlank())
                ? new BigDecimal(body.get("cost").toString()) : null;
        LocalDate calibrationDate = (body.get("calibrationDate") != null && !body.get("calibrationDate").toString().isBlank())
                ? LocalDate.parse(body.get("calibrationDate").toString()) : null;
        LocalDate nextDueDate = (body.get("nextDueDate") != null && !body.get("nextDueDate").toString().isBlank())
                ? LocalDate.parse(body.get("nextDueDate").toString()) : null;
        String calibrationResult = body.get("calibrationResult") != null ? body.get("calibrationResult").toString() : null;
        String calibrationNotes = body.get("calibrationNotes") != null ? body.get("calibrationNotes").toString() : null;
        boolean isManager = resourceAccess.hasAnyRole(auth, "LAB_MANAGER");
        return ResponseEntity.ok(workOrderService.completeWorkOrder(
                id, resolutionNotes, cost, resourceAccess.currentUserId(auth), isManager,
                calibrationDate, nextDueDate, calibrationResult, calibrationNotes));
    }

    @GetMapping("/my-tasks")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_TECHNICIAN')")
    public ResponseEntity<MyTasksResponseDto> getMyTasks(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String priority,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication auth) {
        requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(workOrderService.getMyTasks(
                resourceAccess.currentUserId(auth), status, type, priority, page, size));
    }

    @GetMapping("/technicians")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'INSTITUTION_ADMIN')")
    public ResponseEntity<List<TechnicianWorkloadDto>> getTechnicians(Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(workOrderService.getTechnicianWorkloads(institutionId));
    }

    @PostMapping("/work-orders/{id}/cancel")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER')")
    public ResponseEntity<WorkOrderDto> cancelWorkOrder(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(workOrderService.cancelWorkOrder(
                id, body.get("reason"), resourceAccess.currentUserId(auth), institutionId));
    }

    @PostMapping("/work-orders/{id}/notes")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'LAB_TECHNICIAN')")
    public ResponseEntity<WorkOrderDto> addNote(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            Authentication auth) {
        requireNonSysAdminInstitution(auth);
        boolean isManager = resourceAccess.hasAnyRole(auth, "LAB_MANAGER");
        return ResponseEntity.ok(workOrderService.addServiceLogNote(id, resourceAccess.currentUserId(auth), body.get("notes"), isManager));
    }

    // ---- 3. Preventive Maintenance Schedules ----

    @GetMapping("/schedules")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'INSTITUTION_ADMIN')")
    public ResponseEntity<List<PreventiveScheduleDto>> listSchedules(
            @RequestParam(required = false) Long equipmentId,
            Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(scheduleService.listSchedules(institutionId, equipmentId));
    }

    @GetMapping("/schedules/equipment/{equipmentId}")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.canAccessEquipment(#equipmentId, authentication)")
    public ResponseEntity<List<PreventiveScheduleDto>> getEquipmentSchedules(@PathVariable Long equipmentId) {
        return ResponseEntity.ok(scheduleService.listSchedules(null, equipmentId));
    }

    @PostMapping("/schedules")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER')")
    public ResponseEntity<PreventiveScheduleDto> createSchedule(
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        Long equipmentId = body.get("equipmentId") != null ? Long.valueOf(body.get("equipmentId").toString()) : null;
        String title = body.get("title") != null ? body.get("title").toString() : null;
        String description = body.get("description") != null ? body.get("description").toString() : null;
        Integer repeatPeriodDays = body.get("repeatPeriodDays") != null ? Integer.valueOf(body.get("repeatPeriodDays").toString()) : null;
        LocalDate nextDueDate = (body.get("nextDueDate") != null && !body.get("nextDueDate").toString().isBlank())
                ? LocalDate.parse(body.get("nextDueDate").toString()) : null;
        return ResponseEntity.status(HttpStatus.CREATED).body(scheduleService.createSchedule(
                equipmentId, title, description, repeatPeriodDays, nextDueDate, resourceAccess.currentUserId(auth), institutionId));
    }

    @PutMapping("/schedules/{id}")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER')")
    public ResponseEntity<PreventiveScheduleDto> updateSchedule(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        String title = body.get("title") != null ? body.get("title").toString() : null;
        String description = body.get("description") != null ? body.get("description").toString() : null;
        Integer repeatPeriodDays = body.get("repeatPeriodDays") != null ? Integer.valueOf(body.get("repeatPeriodDays").toString()) : null;
        LocalDate nextDueDate = (body.get("nextDueDate") != null && !body.get("nextDueDate").toString().isBlank())
                ? LocalDate.parse(body.get("nextDueDate").toString()) : null;
        return ResponseEntity.ok(scheduleService.updateSchedule(id, title, description, repeatPeriodDays, nextDueDate, institutionId));
    }

    @PatchMapping("/schedules/{id}/activate")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER')")
    public ResponseEntity<PreventiveScheduleDto> activateSchedule(@PathVariable Long id, Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(scheduleService.setActive(id, true, institutionId));
    }

    @PatchMapping("/schedules/{id}/deactivate")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER')")
    public ResponseEntity<PreventiveScheduleDto> deactivateSchedule(@PathVariable Long id, Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(scheduleService.setActive(id, false, institutionId));
    }

    // ---- 4. Maintenance History & Downtime Analytics ----

    @GetMapping("/analytics/equipment/{equipmentId}/history")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.canAccessEquipment(#equipmentId, authentication)")
    public ResponseEntity<List<DowntimeSummaryDto.EquipmentMaintenanceHistoryDto>> getEquipmentHistory(
            @PathVariable Long equipmentId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(analyticsService.getEquipmentHistory(equipmentId, page, size));
    }

    @GetMapping("/analytics/downtime")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'INSTITUTION_ADMIN')")
    public ResponseEntity<DowntimeSummaryDto> getDowntimeSummary(
            @RequestParam(defaultValue = "INSTITUTION") String scope,
            @RequestParam(required = false) Long scopeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime end,
            Authentication auth) {
        Long institutionId = requireNonSysAdminInstitution(auth);
        return ResponseEntity.ok(analyticsService.getDowntimeSummary(scope, scopeId, institutionId, start, end));
    }
}

