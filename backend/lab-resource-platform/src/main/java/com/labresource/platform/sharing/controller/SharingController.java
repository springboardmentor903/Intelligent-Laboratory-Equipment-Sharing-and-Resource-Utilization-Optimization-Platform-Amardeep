package com.labresource.platform.sharing.controller;

import com.labresource.platform.sharing.dto.ReviewDecision;
import com.labresource.platform.sharing.dto.RevokeRequest;
import com.labresource.platform.sharing.dto.SharedScheduleResponseDto;
import com.labresource.platform.sharing.dto.SharingDiscoveryDto;
import com.labresource.platform.sharing.dto.SharingListingRequest;
import com.labresource.platform.sharing.dto.SharingRequest;
import com.labresource.platform.sharing.dto.UsageFeesResponseDto;
import com.labresource.platform.sharing.entity.AccessGrant;
import com.labresource.platform.sharing.entity.SharingAccessRequest;
import com.labresource.platform.sharing.entity.SharingAgreement;
import com.labresource.platform.sharing.entity.SharingListing;
import com.labresource.platform.sharing.repository.AccessGrantRepository;
import com.labresource.platform.sharing.repository.SharingAgreementRepository;
import com.labresource.platform.sharing.repository.SharingListingRepository;
import com.labresource.platform.sharing.service.SharingService;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/sharing")
public class SharingController {

    private final SharingService sharingService;
    private final UserRepository userRepository;
    private final SharingListingRepository sharingListingRepository;
    private final SharingAgreementRepository sharingAgreementRepository;
    private final AccessGrantRepository accessGrantRepository;

    public SharingController(SharingService sharingService,
                             UserRepository userRepository,
                             SharingListingRepository sharingListingRepository,
                             SharingAgreementRepository sharingAgreementRepository,
                             AccessGrantRepository accessGrantRepository) {
        this.sharingService = sharingService;
        this.userRepository = userRepository;
        this.sharingListingRepository = sharingListingRepository;
        this.sharingAgreementRepository = sharingAgreementRepository;
        this.accessGrantRepository = accessGrantRepository;
    }

    @GetMapping("/listings")
    public List<SharingListing> getActiveListings() {
        return sharingService.getActiveListings();
    }

    @GetMapping("/listings/equipment/{equipmentId}")
    public SharingListing getListingByEquipmentId(@PathVariable Long equipmentId) {
        return sharingService.getListingByEquipmentId(equipmentId)
                .orElse(null);
    }

    @GetMapping("/discovery")
    public Page<SharingDiscoveryDto> getDiscovery(
            @RequestParam(required = false) Long institutionId,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication) {
        Long userId = currentUserIdOrNull(authentication);
        Pageable pageable = PageRequest.of(page, size, Sort.by("updatedAt").descending());
        return sharingService.getDiscovery(userId, institutionId, category, keyword, pageable);
    }

    @PostMapping("/listings")
    public SharingListing createOrUpdateListing(@RequestBody SharingListingRequest request,
                                                Authentication authentication) {
        Long userId = currentUserId(authentication);
        try {
            return sharingService.upsertListing(userId, request.getEquipmentId(), request.getFeePerHour(),
                    request.getExternalSharePercentage(), request.getMinimumNoticeHours(),
                    request.getMaximumBookingHours(), request.getSharingTerms(), request.isActive());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @PostMapping("/requests")
    public SharingAccessRequest submitRequest(@RequestBody SharingRequest request,
                                              Authentication authentication) {
        Long userId = currentUserId(authentication);
        try {
            return sharingService.submitRequest(userId, request.getEquipmentId(), request.getPurpose(),
                    request.getStartDate(), request.getEndDate());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @GetMapping("/requests/my")
    public List<SharingAccessRequest> myRequests(Authentication authentication) {
        return sharingService.getMyRequests(currentUserId(authentication));
    }

    @GetMapping("/requests/department")
    public List<SharingAccessRequest> departmentRequests(Authentication authentication) {
        User user = userRepository.findById(currentUserId(authentication))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        return sharingService.getDepartmentRequests(user.getDepartmentId());
    }

    @GetMapping("/requests/incoming")
    public List<SharingAccessRequest> incomingRequests(Authentication authentication) {
        User user = userRepository.findById(currentUserId(authentication))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        return sharingService.getIncomingRequests(user.getInstitutionId());
    }

    @GetMapping("/requests/outgoing")
    public List<SharingAccessRequest> outgoingRequests(Authentication authentication) {
        User user = userRepository.findById(currentUserId(authentication))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        return sharingService.getRequestsForInstitution(user.getInstitutionId());
    }

    @PostMapping("/requests/{id}/forward")
    public SharingAccessRequest forwardRequest(@PathVariable Long id, @RequestBody(required = false) ReviewDecision decision,
                                               Authentication authentication) {
        Long userId = currentUserId(authentication);
        try {
            return sharingService.forwardRequest(id, userId, decision == null ? null : decision.getRemarks());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @PostMapping("/requests/{id}/reject")
    public SharingAccessRequest rejectRequest(@PathVariable Long id, @RequestBody ReviewDecision decision,
                                              Authentication authentication) {
        Long userId = currentUserId(authentication);
        try {
            return sharingService.rejectRequest(id, userId, decision == null ? null : decision.getRemarks());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @PostMapping("/requests/{id}/approve")
    public SharingAccessRequest approveRequest(@PathVariable Long id, Authentication authentication) {
        Long userId = currentUserId(authentication);
        try {
            return sharingService.approveRequest(id, userId);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @PostMapping("/requests/{id}/withdraw")
    public SharingAccessRequest withdrawRequest(@PathVariable Long id, Authentication authentication) {
        Long userId = currentUserId(authentication);
        try {
            return sharingService.withdrawRequest(id, userId);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @GetMapping("/agreements")
    public List<SharingAgreement> agreements(Authentication authentication) {
        User user = userRepository.findById(currentUserId(authentication))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
        return sharingService.getAgreementsForInstitution(user.getInstitutionId());
    }

    @GetMapping("/agreements/{id}/grants")
    public List<AccessGrant> grants(@PathVariable Long id) {
        return accessGrantRepository.findByAgreementIdOrderByGrantedAtDesc(id);
    }

    @GetMapping("/my-access")
    public List<Map<String, Object>> mySharedAccess(Authentication authentication) {
        Long userId = currentUserId(authentication);
        return sharingService.getMyActiveAgreements(userId);
    }

    @GetMapping("/agreements/{id}/usage-fees")
    public UsageFeesResponseDto getUsageFees(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Authentication authentication) {
        Long userId = currentUserId(authentication);
        return sharingService.getAgreementUsageFees(id, startDate, endDate, userId);
    }

    @GetMapping("/equipment/{equipmentId}/shared-schedule")
    public SharedScheduleResponseDto getSharedSchedule(
            @PathVariable Long equipmentId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endDate,
            Authentication authentication) {
        Long userId = currentUserIdOrNull(authentication);
        return sharingService.getSharedSchedule(equipmentId, startDate, endDate, userId);
    }

    @PostMapping("/agreements/{id}/revoke")
    public SharingAgreement revokeAgreement(@PathVariable Long id, @RequestBody RevokeRequest request,
                                             Authentication authentication) {
        Long userId = currentUserId(authentication);
        try {
            return sharingService.revokeAgreement(id, userId, request == null ? null : request.getReason());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @PostMapping("/agreements/{agreementId}/grants/{userId}/revoke")
    public AccessGrant revokeGrant(@PathVariable Long agreementId, @PathVariable Long userId,
                                   @RequestBody RevokeRequest request, Authentication authentication) {
        Long actorId = currentUserId(authentication);
        try {
            return sharingService.revokeGrant(agreementId, userId, actorId, request == null ? null : request.getReason());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    private Long currentUserId(Authentication authentication) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        Optional<User> user = userRepository.findByEmail(authentication.getName());
        if (user.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found");
        }
        return user.get().getId();
    }

    private Long currentUserIdOrNull(Authentication authentication) {
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            return null;
        }
        return userRepository.findByEmail(authentication.getName()).map(User::getId).orElse(null);
    }
}
