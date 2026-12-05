package com.labresource.platform.dashboard.controller;

import com.labresource.platform.common.security.ResourceAccessPolicy;
import com.labresource.platform.dashboard.dto.*;
import com.labresource.platform.dashboard.service.DashboardCacheService;
import com.labresource.platform.dashboard.service.DashboardService;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;
    private final DashboardCacheService cacheService;
    private final ResourceAccessPolicy resourceAccess;
    private final UserRepository userRepository;

    public DashboardController(
            DashboardService dashboardService,
            DashboardCacheService cacheService,
            ResourceAccessPolicy resourceAccess,
            UserRepository userRepository) {
        this.dashboardService = dashboardService;
        this.cacheService = cacheService;
        this.resourceAccess = resourceAccess;
        this.userRepository = userRepository;
    }

    @GetMapping("/researcher")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'RESEARCHER_STUDENT')")
    public ResponseEntity<ResearcherDashboardDto> getResearcherDashboard(Authentication auth) {
        Long userId = resourceAccess.currentUserId(auth);
        Long instId = userRepository.findById(userId).map(User::getInstitutionId).orElse(null);
        // Never cached per requirement
        return ResponseEntity.ok(dashboardService.getResearcherDashboard(userId, instId));
    }

    @GetMapping("/manager")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'LAB_MANAGER', 'DEPARTMENT_HEAD')")
    public ResponseEntity<ManagerDashboardDto> getManagerDashboard(
            @RequestParam(required = false) Long departmentId,
            @RequestParam(defaultValue = "30") int days,
            Authentication auth) {
        Long instId = resourceAccess.scopedInstitutionId(null, auth);
        boolean isLabManager = resourceAccess.hasAnyRole(auth, "LAB_MANAGER");
        Long scopedDept = departmentId;
        if (!isLabManager) {
            User u = userRepository.findById(resourceAccess.currentUserId(auth)).orElse(null);
            if (u == null || u.getDepartmentId() == null) {
                throw new AccessDeniedException("Department Head must belong to a department");
            }
            scopedDept = u.getDepartmentId();
        }
        final Long finalDept = scopedDept;
        String cacheKey = "manager:" + instId + ":" + isLabManager + ":" + finalDept + ":" + days;
        return ResponseEntity.ok(cacheService.getOrCompute(cacheKey,
                () -> dashboardService.getManagerDashboard(instId, finalDept, isLabManager, days)));
    }

    @GetMapping("/institution")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'SYSTEM_ADMIN')")
    public ResponseEntity<InstitutionDashboardDto> getInstitutionDashboard(
            @RequestParam(required = false) Long institutionId,
            @RequestParam(defaultValue = "30") int days,
            Authentication auth) {
        Long scopedInst = resourceAccess.scopedInstitutionId(institutionId, auth);
        if (scopedInst == null) {
            throw new IllegalArgumentException("Institution ID is required");
        }
        String cacheKey = "institution:" + scopedInst + ":" + days;
        return ResponseEntity.ok(cacheService.getOrCompute(cacheKey,
                () -> dashboardService.getInstitutionDashboard(scopedInst, days)));
    }

    @GetMapping("/institution/procurement")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'SYSTEM_ADMIN')")
    public ResponseEntity<List<ProcurementRecommendationDto.Item>> getProcurement(
            @RequestParam(required = false) Long institutionId,
            Authentication auth) {
        Long scopedInst = resourceAccess.scopedInstitutionId(institutionId, auth);
        String cacheKey = "procurement:" + scopedInst;
        return ResponseEntity.ok(cacheService.getOrCompute(cacheKey,
                () -> dashboardService.getProcurementRecommendations(scopedInst)));
    }

    @GetMapping("/institution/lifecycle")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'SYSTEM_ADMIN')")
    public ResponseEntity<ProcurementRecommendationDto.LifecyclePage> getLifecycle(
            @RequestParam(required = false) Long institutionId,
            @RequestParam(defaultValue = "equipmentName") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication auth) {
        Long scopedInst = resourceAccess.scopedInstitutionId(institutionId, auth);
        String cacheKey = "lifecycle:" + scopedInst + ":" + sortBy + ":" + sortDir + ":" + page + ":" + size;
        return ResponseEntity.ok(cacheService.getOrCompute(cacheKey,
                () -> dashboardService.getEquipmentLifecycle(scopedInst, sortBy, sortDir, page, size)));
    }

    @GetMapping("/institution/system")
    @PreAuthorize("@resourceAccess.hasAnyRole(authentication, 'INSTITUTION_ADMIN', 'SYSTEM_ADMIN')")
    public ResponseEntity<ProcurementRecommendationDto.SystemMonitoringDto> getSystemMonitoring(
            @RequestParam(required = false) Long institutionId,
            Authentication auth) {
        Long scopedInst = resourceAccess.scopedInstitutionId(institutionId, auth);
        return ResponseEntity.ok(dashboardService.getSystemMonitoring(scopedInst));
    }
}
