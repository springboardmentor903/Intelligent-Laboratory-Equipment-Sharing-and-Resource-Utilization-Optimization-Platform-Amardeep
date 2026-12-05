package com.labresource.platform.calibration.controller;

import com.labresource.platform.calibration.dto.CalibrationOverviewDto;
import com.labresource.platform.calibration.service.CalibrationTrackingService;
import com.labresource.platform.common.security.ResourceAccessPolicy;
import com.labresource.platform.maintenance.dto.WorkOrderDto;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.service.WorkOrderService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/calibration")
public class CalibrationTrackingController {

    private final CalibrationTrackingService trackingService;
    private final WorkOrderService workOrderService;
    private final ResourceAccessPolicy resourceAccess;

    public CalibrationTrackingController(
            CalibrationTrackingService trackingService,
            WorkOrderService workOrderService,
            ResourceAccessPolicy resourceAccess) {
        this.trackingService = trackingService;
        this.workOrderService = workOrderService;
        this.resourceAccess = resourceAccess;
    }

    private Long requireInstitution(Authentication auth) {
        if (resourceAccess.isSystemAdmin(auth)) {
            throw new AccessDeniedException("System Administrators do not have calibration maintenance access");
        }
        return resourceAccess.scopedInstitutionId(null, auth);
    }

    @GetMapping("/overview")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_TECHNICIAN', 'LAB_MANAGER', 'INSTITUTION_ADMIN')")
    public ResponseEntity<CalibrationOverviewDto.PageResponse> getOverview(
            @RequestParam(required = false) Long departmentId,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "daysUntilDue") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication auth) {
        Long institutionId = requireInstitution(auth);
        return ResponseEntity.ok(trackingService.getOverview(institutionId, departmentId, state, keyword, sortBy, sortDir, page, size));
    }

    @GetMapping("/reminders")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_TECHNICIAN', 'LAB_MANAGER', 'INSTITUTION_ADMIN')")
    public ResponseEntity<List<CalibrationOverviewDto>> getReminders(Authentication auth) {
        Long institutionId = requireInstitution(auth);
        return ResponseEntity.ok(trackingService.getReminders(institutionId));
    }

    @PostMapping("/equipment/{equipmentId}/work-order")
    @PreAuthorize("!@resourceAccess.isSystemAdmin(authentication) and @resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER')")
    public ResponseEntity<WorkOrderDto> createCalibrationWorkOrder(@PathVariable Long equipmentId, Authentication auth) {
        Long institutionId = requireInstitution(auth);
        Long actorId = resourceAccess.currentUserId(auth);
        WorkOrder wo = trackingService.createCalibrationWorkOrder(equipmentId, actorId, institutionId);
        return ResponseEntity.status(HttpStatus.CREATED).body(workOrderService.getWorkOrder(wo.getId()));
    }
}
