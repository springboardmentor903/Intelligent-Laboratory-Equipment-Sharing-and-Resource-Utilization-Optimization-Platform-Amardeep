package com.labresource.platform.sharing.service;

import com.labresource.platform.booking.entity.Booking;
import com.labresource.platform.booking.entity.BookingAuditLog;
import com.labresource.platform.booking.event.BookingReleasedEvent;
import com.labresource.platform.booking.repository.BookingAuditLogRepository;
import com.labresource.platform.booking.repository.BookingRepository;
import com.labresource.platform.booking.waitlist.entity.WaitlistEntry;
import com.labresource.platform.booking.waitlist.repository.WaitlistRepository;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.entity.EquipmentOperatingHours;
import com.labresource.platform.equipment.repository.EquipmentOperatingHoursRepository;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.institution.entity.Institution;
import com.labresource.platform.institution.repository.InstitutionRepository;
import com.labresource.platform.notification.service.NotificationService;
import com.labresource.platform.sharing.dto.SharedScheduleResponseDto;
import com.labresource.platform.sharing.dto.SharingDiscoveryDto;
import com.labresource.platform.sharing.dto.UsageFeesResponseDto;
import com.labresource.platform.sharing.entity.AccessGrant;
import com.labresource.platform.sharing.entity.SharingAccessRequest;
import com.labresource.platform.sharing.entity.SharingAgreement;
import com.labresource.platform.sharing.entity.SharingListing;
import com.labresource.platform.sharing.repository.AccessGrantRepository;
import com.labresource.platform.sharing.repository.SharingAccessRequestRepository;
import com.labresource.platform.sharing.repository.SharingAgreementRepository;
import com.labresource.platform.sharing.repository.SharingListingRepository;
import com.labresource.platform.user.entity.Role;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.entity.UserRole;
import com.labresource.platform.user.repository.RoleRepository;
import com.labresource.platform.user.repository.UserRepository;
import com.labresource.platform.user.repository.UserRoleRepository;
import com.labresource.platform.utilization.entity.Utilization;
import com.labresource.platform.utilization.repository.UtilizationRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class SharingService {

    private final SharingListingRepository sharingListingRepository;
    private final SharingAccessRequestRepository requestRepository;
    private final SharingAgreementRepository agreementRepository;
    private final AccessGrantRepository accessGrantRepository;
    private final EquipmentRepository equipmentRepository;
    private final UserRepository userRepository;

    @Autowired(required = false)
    private InstitutionRepository institutionRepository;

    @Autowired(required = false)
    private BookingRepository bookingRepository;

    @Autowired(required = false)
    private BookingAuditLogRepository bookingAuditLogRepository;

    @Autowired(required = false)
    private ApplicationEventPublisher eventPublisher;

    @Autowired(required = false)
    private WaitlistRepository waitlistRepository;

    @Autowired(required = false)
    private UtilizationRepository utilizationRepository;

    @Autowired(required = false)
    private EquipmentOperatingHoursRepository operatingHoursRepository;

    @Autowired(required = false)
    private UserRoleRepository userRoleRepository;

    @Autowired(required = false)
    private RoleRepository roleRepository;

    @Autowired(required = false)
    private SharingFeeService sharingFeeService;

    @Autowired(required = false)
    private NotificationService notificationService;

    public SharingService(SharingListingRepository sharingListingRepository,
                          SharingAccessRequestRepository requestRepository,
                          SharingAgreementRepository agreementRepository,
                          AccessGrantRepository accessGrantRepository,
                          EquipmentRepository equipmentRepository,
                          UserRepository userRepository) {
        this.sharingListingRepository = sharingListingRepository;
        this.requestRepository = requestRepository;
        this.agreementRepository = agreementRepository;
        this.accessGrantRepository = accessGrantRepository;
        this.equipmentRepository = equipmentRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public SharingListing upsertListing(Long userId, Long equipmentId, BigDecimal feePerHour,
                                        BigDecimal externalSharePercentage, Integer minimumNoticeHours,
                                        Integer maximumBookingHours, String sharingTerms, boolean active) {
        Equipment equipment = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + equipmentId));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));

        if (!isInstitutionAdministratorOrSystemAdmin(user)) {
            throw new IllegalArgumentException("Only Institution Administrators or System Administrators can manage sharing listings.");
        }

        if (!Objects.equals(user.getInstitutionId(), equipment.getInstitutionId()) && !hasSystemAdminRole(user)) {
            throw new IllegalArgumentException("You can only manage listings for your institution.");
        }

        if (equipment.getShareable() == null || !equipment.getShareable()) {
            throw new IllegalArgumentException("Equipment must be marked as shareable before creating a listing.");
        }

        if (feePerHour == null || feePerHour.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Fee per hour must be greater than zero.");
        }
        if (externalSharePercentage == null) {
            externalSharePercentage = BigDecimal.ZERO;
        }
        if (externalSharePercentage.compareTo(BigDecimal.ZERO) < 0 || externalSharePercentage.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("External share percentage must be between 0 and 100.");
        }
        if (minimumNoticeHours == null || minimumNoticeHours < 0) {
            throw new IllegalArgumentException("Minimum notice hours must be zero or greater.");
        }
        if (maximumBookingHours == null || maximumBookingHours <= 0) {
            throw new IllegalArgumentException("Maximum booking hours must be greater than zero.");
        }
        if (sharingTerms == null || sharingTerms.isBlank()) {
            throw new IllegalArgumentException("Sharing terms are required.");
        }

        SharingListing listing = sharingListingRepository.findByEquipmentId(equipmentId)
                .orElse(new SharingListing());

        listing.setEquipmentId(equipmentId);
        listing.setOwnerInstitutionId(equipment.getInstitutionId());
        listing.setFeePerHour(feePerHour);
        listing.setExternalSharePercentage(externalSharePercentage);
        listing.setMinimumNoticeHours(minimumNoticeHours);
        listing.setMaximumBookingHours(maximumBookingHours);
        listing.setSharingTerms(sharingTerms.trim());
        listing.setActive(active);
        listing.setUpdatedAt(LocalDateTime.now());
        if (listing.getCreatedAt() == null) {
            listing.setCreatedAt(LocalDateTime.now());
        }
        return sharingListingRepository.save(listing);
    }

    @Transactional(readOnly = true)
    public List<SharingListing> getActiveListings() {
        return sharingListingRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public Optional<SharingListing> getListingByEquipmentId(Long equipmentId) {
        return sharingListingRepository.findByEquipmentId(equipmentId);
    }

    @Transactional(readOnly = true)
    public Page<SharingDiscoveryDto> getDiscovery(Long currentUserId, Long filterInstitutionId, String category, String keyword, Pageable pageable) {
        User currentUser = currentUserId != null ? userRepository.findById(currentUserId).orElse(null) : null;
        Long excludeInstitutionId = (currentUser != null && currentUser.getInstitutionId() != null) ? currentUser.getInstitutionId() : null;

        String normalizedCategory = (category == null || category.isBlank()) ? null : category.trim();
        String normalizedKeyword = (keyword == null || keyword.isBlank()) ? null : keyword.trim();

        Page<SharingListing> listingsPage = sharingListingRepository.searchDiscoveryListings(
                excludeInstitutionId, filterInstitutionId, normalizedCategory, normalizedKeyword, pageable);

        return listingsPage.map(listing -> {
            Equipment eq = equipmentRepository.findById(listing.getEquipmentId()).orElse(null);
            Institution inst = listing.getOwnerInstitutionId() != null && institutionRepository != null
                    ? institutionRepository.findById(listing.getOwnerInstitutionId()).orElse(null)
                    : null;

            SharingDiscoveryDto dto = SharingDiscoveryDto.builder()
                    .listingId(listing.getId())
                    .equipmentId(listing.getEquipmentId())
                    .equipmentName(eq != null ? eq.getName() : "Equipment #" + listing.getEquipmentId())
                    .assetTag(eq != null ? eq.getAssetTag() : null)
                    .category(eq != null ? eq.getCategory() : null)
                    .description(eq != null ? eq.getDescription() : null)
                    .location(eq != null ? eq.getLabLocation() : null)
                    .ownerInstitutionId(listing.getOwnerInstitutionId())
                    .ownerInstitutionName(inst != null ? inst.getName() : "Institution #" + listing.getOwnerInstitutionId())
                    .feePerHour(listing.getFeePerHour())
                    .externalSharePercentage(listing.getExternalSharePercentage())
                    .minimumNoticeHours(listing.getMinimumNoticeHours())
                    .maximumBookingHours(listing.getMaximumBookingHours())
                    .sharingTerms(listing.getSharingTerms())
                    .active(listing.isActive())
                    .build();

            if (currentUser != null) {
                List<SharingAccessRequest> userRequests = requestRepository.findByEquipmentIdOrderByCreatedAtDesc(listing.getEquipmentId())
                        .stream()
                        .filter(r -> Objects.equals(r.getRequesterUserId(), currentUser.getId()))
                        .toList();
                if (!userRequests.isEmpty()) {
                    SharingAccessRequest latestReq = userRequests.get(0);
                    dto.setUserRequestStatus(latestReq.getStatus());
                    dto.setUserRequestId(latestReq.getId());
                }

                if (currentUser.getInstitutionId() != null) {
                    List<SharingAgreement> agreements = agreementRepository.findByEquipmentIdOrderByCreatedAtDesc(listing.getEquipmentId());
                    for (SharingAgreement agr : agreements) {
                        if ("ACTIVE".equalsIgnoreCase(agr.getStatus()) &&
                                Objects.equals(agr.getPartnerInstitutionId(), currentUser.getInstitutionId()) &&
                                (agr.getAgreementEndDate() == null || !agr.getAgreementEndDate().isBefore(LocalDate.now()))) {
                            dto.setActiveAgreementId(agr.getId());
                            dto.setAgreementStartDate(agr.getAgreementStartDate());
                            dto.setAgreementEndDate(agr.getAgreementEndDate());
                            dto.setAllowedHours(agr.getAllowedHours());

                            boolean hasGrant = accessGrantRepository.findByAgreementIdAndUserId(agr.getId(), currentUser.getId())
                                    .map(g -> "ACTIVE".equalsIgnoreCase(g.getStatus()))
                                    .orElse(false);
                            dto.setHasActiveGrant(hasGrant);
                            break;
                        }
                    }
                }
            }

            return dto;
        });
    }

    @Transactional
    public SharingAccessRequest submitRequest(Long requesterId, Long equipmentId, String purpose,
                                              LocalDate startDate, LocalDate endDate) {
        if (purpose == null || purpose.isBlank()) {
            throw new IllegalArgumentException("Purpose is required.");
        }
        if (purpose.length() > 500) {
            throw new IllegalArgumentException("Purpose must not exceed 500 characters.");
        }
        if (startDate == null || endDate == null || !endDate.isAfter(startDate)) {
            throw new IllegalArgumentException("A valid request date range is required.");
        }

        Equipment equipment = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + equipmentId));
        User requester = userRepository.findById(requesterId)
                .orElseThrow(() -> new IllegalArgumentException("Requester not found: " + requesterId));

        if (requester.getInstitutionId() == null || Objects.equals(requester.getInstitutionId(), equipment.getInstitutionId())) {
            throw new IllegalArgumentException("Only users from another institution can request external access.");
        }

        SharingListing listing = sharingListingRepository.findByEquipmentIdAndActiveTrue(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("This equipment is not currently listed for external sharing."));

        long overlaps = requestRepository.countOpenOverlaps(
                equipmentId,
                requesterId,
                startDate,
                endDate,
                List.of("PENDING", "FORWARDED", "APPROVED")
        );
        if (overlaps > 0) {
            throw new IllegalArgumentException("You already have an open request for this equipment overlapping the requested dates.");
        }

        SharingAccessRequest request = new SharingAccessRequest();
        request.setEquipmentId(equipmentId);
        request.setRequesterUserId(requesterId);
        request.setRequestingInstitutionId(requester.getInstitutionId());
        request.setPurpose(purpose.trim());
        request.setStartDate(startDate);
        request.setEndDate(endDate);
        request.setStatus("PENDING");
        request.setUpdatedAt(LocalDateTime.now());
        SharingAccessRequest saved = requestRepository.save(request);
        if (notificationService != null) {
            notificationService.notifyInstitutionRole(
                    requester.getInstitutionId(),
                    "INSTITUTION_ADMIN",
                    "SHARING_REQUEST_SUBMITTED",
                    "New Sharing Request Submitted",
                    "A sharing request for " + equipment.getName() + " awaits your review.",
                    "SHARING_REQUEST",
                    saved.getId(),
                    false
            );
        }
        return saved;
    }

    @Transactional
    public SharingAccessRequest forwardRequest(Long requestId, Long reviewerUserId, String remarks) {
        SharingAccessRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found: " + requestId));
        if (!"PENDING".equalsIgnoreCase(request.getStatus())) {
            throw new IllegalArgumentException("Only pending requests can be forwarded.");
        }

        User reviewer = userRepository.findById(reviewerUserId)
                .orElseThrow(() -> new IllegalArgumentException("Reviewer not found: " + reviewerUserId));
        if (!isInstitutionAdministrator(reviewer) && !hasSystemAdminRole(reviewer)) {
            throw new IllegalArgumentException("Only an Institution Administrator can forward a request.");
        }
        if (reviewer.getInstitutionId() == null || !Objects.equals(reviewer.getInstitutionId(), request.getRequestingInstitutionId())) {
            throw new IllegalArgumentException("The requesting institution must review this request before forwarding.");
        }

        request.setRequesterReviewedBy(reviewerUserId);
        request.setRequesterReviewedAt(LocalDateTime.now());
        request.setRequesterReviewRemarks(remarks != null ? remarks.trim() : null);
        request.setStatus("FORWARDED");
        request.setUpdatedAt(LocalDateTime.now());
        SharingAccessRequest saved = requestRepository.save(request);
        if (notificationService != null) {
            equipmentRepository.findById(saved.getEquipmentId()).ifPresent(eq ->
                    notificationService.notifyInstitutionRole(
                            eq.getInstitutionId(),
                            "INSTITUTION_ADMIN",
                            "SHARING_REQUEST_FORWARDED",
                            "Incoming Sharing Request Forwarded",
                            "A sharing request for " + eq.getName() + " has been forwarded for approval.",
                            "SHARING_REQUEST",
                            saved.getId(),
                            false
                    ));
        }
        return saved;
    }

    @Transactional
    public SharingAccessRequest rejectRequest(Long requestId, Long reviewerUserId, String remarks) {
        SharingAccessRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found: " + requestId));
        if (remarks == null || remarks.isBlank()) {
            throw new IllegalArgumentException("A rejection remark is required.");
        }
        if (remarks.trim().length() > 500) {
            throw new IllegalArgumentException("Remarks must not exceed 500 characters.");
        }
        if (!isOpenStatus(request.getStatus())) {
            throw new IllegalArgumentException("Only active requests can be rejected.");
        }

        User reviewer = userRepository.findById(reviewerUserId)
                .orElseThrow(() -> new IllegalArgumentException("Reviewer not found: " + reviewerUserId));
        Equipment equipment = equipmentRepository.findById(request.getEquipmentId())
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + request.getEquipmentId()));

        boolean canRejectRequest = (request.getRequesterUserId().equals(reviewerUserId))
                || (requesterInstitutionMatches(reviewer, request) && isInstitutionAdministrator(reviewer))
                || (Objects.equals(reviewer.getInstitutionId(), equipment.getInstitutionId()) && isInstitutionAdministrator(reviewer))
                || hasSystemAdminRole(reviewer);

        if (!canRejectRequest) {
            throw new IllegalArgumentException("You are not allowed to reject this request.");
        }

        if ("PENDING".equalsIgnoreCase(request.getStatus())) {
            request.setRequesterReviewedBy(reviewerUserId);
            request.setRequesterReviewedAt(LocalDateTime.now());
            request.setRequesterReviewRemarks(remarks.trim());
        }
        if ("FORWARDED".equalsIgnoreCase(request.getStatus())) {
            request.setFinalReviewedBy(reviewerUserId);
            request.setFinalReviewedAt(LocalDateTime.now());
            request.setFinalReviewRemarks(remarks.trim());
        }
        request.setStatus("REJECTED");
        request.setUpdatedAt(LocalDateTime.now());
        SharingAccessRequest saved = requestRepository.save(request);
        if (notificationService != null) {
            notificationService.createNotification(
                    saved.getRequesterUserId(),
                    "SHARING_REQUEST_REJECTED",
                    "Sharing Request Rejected",
                    "Your sharing request for " + equipment.getName() + " was rejected: " + remarks.trim(),
                    "SHARING_REQUEST",
                    saved.getId(),
                    false
            );
        }
        return saved;
    }

    @Transactional
    public SharingAccessRequest approveRequest(Long requestId, Long reviewerUserId) {
        SharingAccessRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found: " + requestId));
        if (!"FORWARDED".equalsIgnoreCase(request.getStatus())) {
            throw new IllegalArgumentException("Only forwarded requests can be approved.");
        }

        Equipment equipment = equipmentRepository.findById(request.getEquipmentId())
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + request.getEquipmentId()));
        User reviewer = userRepository.findById(reviewerUserId)
                .orElseThrow(() -> new IllegalArgumentException("Reviewer not found: " + reviewerUserId));

        if (!Objects.equals(reviewer.getInstitutionId(), equipment.getInstitutionId()) && !hasSystemAdminRole(reviewer)) {
            throw new IllegalArgumentException("Only the equipment owner institution can approve this request.");
        }

        request.setFinalReviewedBy(reviewerUserId);
        request.setFinalReviewedAt(LocalDateTime.now());
        request.setStatus("APPROVED");
        request.setUpdatedAt(LocalDateTime.now());
        requestRepository.save(request);

        SharingListing listing = sharingListingRepository.findByEquipmentIdAndActiveTrue(request.getEquipmentId())
                .orElseThrow(() -> new IllegalArgumentException("Equipment is not currently listed for sharing."));

        SharingAgreement agreement = new SharingAgreement();
        agreement.setRequestId(request.getId());
        agreement.setOwnerInstitutionId(equipment.getInstitutionId());
        agreement.setPartnerInstitutionId(request.getRequestingInstitutionId());
        agreement.setEquipmentId(request.getEquipmentId());
        agreement.setAgreementStartDate(request.getStartDate());
        agreement.setAgreementEndDate(request.getEndDate());
        agreement.setAllowedHours("09:00-17:00");
        agreement.setFeePerHour(listing.getFeePerHour());
        agreement.setStatus("ACTIVE");
        agreement.setApprovedByUserId(reviewerUserId);
        agreement.setApprovedAt(LocalDateTime.now());
        agreement = agreementRepository.save(agreement);

        AccessGrant grant = new AccessGrant();
        grant.setAgreementId(agreement.getId());
        grant.setUserId(request.getRequesterUserId());
        grant.setStatus("ACTIVE");
        accessGrantRepository.save(grant);

        if (notificationService != null) {
            notificationService.createNotification(
                    request.getRequesterUserId(),
                    "SHARING_REQUEST_APPROVED",
                    "Sharing Request Approved",
                    "Your sharing request for " + equipment.getName() + " has been approved.",
                    "SHARING_REQUEST",
                    request.getId(),
                    false
            );
        }
        return request;
    }

    @Transactional
    public SharingAccessRequest withdrawRequest(Long requestId, Long userId) {
        SharingAccessRequest request = requestRepository.findByIdForUpdate(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Request not found: " + requestId));
        if (!Objects.equals(request.getRequesterUserId(), userId)) {
            throw new IllegalArgumentException("You can only withdraw your own requests.");
        }
        if (!"PENDING".equalsIgnoreCase(request.getStatus()) && !"FORWARDED".equalsIgnoreCase(request.getStatus())) {
            throw new IllegalArgumentException("This request can no longer be withdrawn.");
        }
        request.setStatus("WITHDRAWN");
        request.setUpdatedAt(LocalDateTime.now());
        return requestRepository.save(request);
    }

    @Transactional(readOnly = true)
    public List<SharingAccessRequest> getMyRequests(Long userId) {
        return requestRepository.findByRequesterUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public List<SharingAccessRequest> getDepartmentRequests(Long departmentId) {
        if (departmentId == null) {
            return Collections.emptyList();
        }
        List<User> deptUsers = userRepository.findByDepartmentId(departmentId);
        if (deptUsers.isEmpty()) {
            return Collections.emptyList();
        }
        List<Long> userIds = deptUsers.stream().map(User::getId).toList();
        return requestRepository.findByRequesterUserIdInOrderByCreatedAtDesc(userIds);
    }

    @Transactional(readOnly = true)
    public List<SharingAccessRequest> getRequestsForInstitution(Long institutionId) {
        return requestRepository.findByRequestingInstitutionIdOrderByCreatedAtDesc(institutionId);
    }

    @Transactional(readOnly = true)
    public List<SharingAccessRequest> getIncomingRequests(Long institutionId) {
        List<SharingAccessRequest> result = new ArrayList<>();
        for (SharingAccessRequest request : requestRepository.findAll()) {
            Equipment equipment = equipmentRepository.findById(request.getEquipmentId()).orElse(null);
            if (equipment != null && Objects.equals(equipment.getInstitutionId(), institutionId) && "FORWARDED".equalsIgnoreCase(request.getStatus())) {
                result.add(request);
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<SharingAgreement> getAgreementsForInstitution(Long institutionId) {
        List<SharingAgreement> agreements = new ArrayList<>();
        agreements.addAll(agreementRepository.findByOwnerInstitutionIdOrderByCreatedAtDesc(institutionId));
        agreements.addAll(agreementRepository.findByPartnerInstitutionIdOrderByCreatedAtDesc(institutionId));
        return agreements;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> getMyActiveAgreements(Long userId) {
        List<AccessGrant> grants = accessGrantRepository.findByUserIdAndStatus(userId, "ACTIVE");
        List<Map<String, Object>> list = new ArrayList<>();
        for (AccessGrant grant : grants) {
            SharingAgreement agreement = agreementRepository.findById(grant.getAgreementId()).orElse(null);
            if (agreement == null || "REVOKED".equalsIgnoreCase(agreement.getStatus())) {
                continue;
            }
            Equipment eq = equipmentRepository.findById(agreement.getEquipmentId()).orElse(null);
            Institution ownerInst = institutionRepository != null && agreement.getOwnerInstitutionId() != null
                    ? institutionRepository.findById(agreement.getOwnerInstitutionId()).orElse(null)
                    : null;
            SharingListing listing = sharingListingRepository.findByEquipmentId(agreement.getEquipmentId()).orElse(null);

            boolean isExpired = agreement.getAgreementEndDate() != null && agreement.getAgreementEndDate().isBefore(LocalDate.now());

            Map<String, Object> map = new LinkedHashMap<>();
            map.put("agreementId", agreement.getId());
            map.put("equipmentId", agreement.getEquipmentId());
            map.put("equipmentName", eq != null ? eq.getName() : "Equipment #" + agreement.getEquipmentId());
            map.put("assetTag", eq != null ? eq.getAssetTag() : null);
            map.put("ownerInstitutionId", agreement.getOwnerInstitutionId());
            map.put("ownerInstitutionName", ownerInst != null ? ownerInst.getName() : "Institution #" + agreement.getOwnerInstitutionId());
            map.put("agreementStartDate", agreement.getAgreementStartDate());
            map.put("agreementEndDate", agreement.getAgreementEndDate());
            map.put("allowedHours", agreement.getAllowedHours());
            map.put("feePerHour", agreement.getFeePerHour());
            map.put("status", isExpired ? "EXPIRED" : agreement.getStatus());
            map.put("minimumNoticeHours", listing != null ? listing.getMinimumNoticeHours() : 0);
            map.put("maximumBookingHours", listing != null ? listing.getMaximumBookingHours() : 24);
            map.put("grantId", grant.getId());
            list.add(map);
        }
        return list;
    }

    @Transactional
    public SharingAgreement revokeAgreement(Long agreementId, Long actorUserId, String reason) {
        SharingAgreement agreement = agreementRepository.findById(agreementId)
                .orElseThrow(() -> new IllegalArgumentException("Agreement not found: " + agreementId));
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A revocation reason is required.");
        }
        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new IllegalArgumentException("Actor not found: " + actorUserId));
        if (!Objects.equals(actor.getInstitutionId(), agreement.getOwnerInstitutionId()) && !hasSystemAdminRole(actor)) {
            throw new IllegalArgumentException("Only the owner institution administrator can revoke this agreement.");
        }
        agreement.setStatus("REVOKED");
        agreement.setRevokedByUserId(actorUserId);
        agreement.setRevokedAt(LocalDateTime.now());
        agreement.setRevocationReason(reason.trim());
        SharingAgreement saved = agreementRepository.save(agreement);

        cancelFutureBookingsForAgreement(agreementId, null);
        if (notificationService != null) {
            notificationService.notifyInstitutionRole(
                    saved.getPartnerInstitutionId(),
                    "INSTITUTION_ADMIN",
                    "AGREEMENT_REVOKED",
                    "Sharing Agreement Revoked",
                    "Sharing agreement #" + saved.getId() + " was revoked: " + saved.getRevocationReason(),
                    "AGREEMENT",
                    saved.getId(),
                    true
            );
        }
        return saved;
    }

    @Transactional
    public AccessGrant revokeGrant(Long agreementId, Long userId, Long actorUserId, String reason) {
        AccessGrant grant = accessGrantRepository.findByAgreementIdAndUserId(agreementId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Grant not found for this user."));
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("A revocation reason is required.");
        }
        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new IllegalArgumentException("Actor not found: " + actorUserId));
        SharingAgreement agreement = agreementRepository.findById(agreementId)
                .orElseThrow(() -> new IllegalArgumentException("Agreement not found: " + agreementId));
        if (!Objects.equals(actor.getInstitutionId(), agreement.getOwnerInstitutionId()) && !hasSystemAdminRole(actor)) {
            throw new IllegalArgumentException("Only the owner institution administrator can revoke a grant.");
        }
        grant.setStatus("REVOKED");
        grant.setRevokedAt(LocalDateTime.now());
        grant.setRevocationReason(reason.trim());
        AccessGrant saved = accessGrantRepository.save(grant);

        cancelFutureBookingsForAgreement(agreementId, userId);
        if (notificationService != null) {
            notificationService.createNotification(
                    userId,
                    "GRANT_REVOKED",
                    "Shared Equipment Access Revoked",
                    "Your access grant under agreement #" + agreementId + " was revoked: " + saved.getRevocationReason(),
                    "AGREEMENT",
                    agreementId,
                    true
            );
        }
        return saved;
    }

    private void cancelFutureBookingsForAgreement(Long agreementId, Long specificUserId) {
        if (bookingRepository == null) return;
        List<Booking> bookings = bookingRepository.findBySharingAgreementId(agreementId);
        LocalDateTime now = LocalDateTime.now();
        for (Booking booking : bookings) {
            if (specificUserId != null && !Objects.equals(booking.getUserId(), specificUserId)) {
                continue;
            }
            if (booking.getStartTime() != null && booking.getStartTime().isAfter(now)) {
                String st = booking.getStatus() != null ? booking.getStatus().toUpperCase() : "";
                if ("PENDING".equals(st) || "PENDING_APPROVAL".equals(st) || "CONFIRMED".equals(st)) {
                    booking.setStatus("CANCELLED");
                    bookingRepository.save(booking);
                    if (bookingAuditLogRepository != null) {
                        BookingAuditLog audit = new BookingAuditLog(
                                booking.getId(), "CANCELLED", booking.getStatus(), "CANCELLED", "SYSTEM/REVOKED");
                        bookingAuditLogRepository.save(audit);
                    }
                    if (eventPublisher != null) {
                        eventPublisher.publishEvent(new BookingReleasedEvent(booking.getEquipmentId(), booking.getStartTime(), booking.getEndTime()));
                    }
                }
            }
        }
    }

    @Transactional(readOnly = true)
    public UsageFeesResponseDto getAgreementUsageFees(Long agreementId, LocalDate startDate, LocalDate endDate, Long actorUserId) {
        SharingAgreement agreement = agreementRepository.findById(agreementId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Agreement not found: " + agreementId));

        User actor = userRepository.findById(actorUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));

        boolean isSystemAdmin = hasSystemAdminRole(actor);
        boolean isOwnerAdmin = Objects.equals(actor.getInstitutionId(), agreement.getOwnerInstitutionId()) && isInstitutionAdministrator(actor);
        boolean isPartnerAdmin = Objects.equals(actor.getInstitutionId(), agreement.getPartnerInstitutionId()) && isInstitutionAdministrator(actor);
        boolean isGrantUser = accessGrantRepository.findByAgreementIdAndUserId(agreementId, actorUserId).isPresent();

        if (!isSystemAdmin && !isOwnerAdmin && !isPartnerAdmin && !isGrantUser) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have permission to view usage fees for this agreement.");
        }

        Equipment eq = equipmentRepository.findById(agreement.getEquipmentId()).orElse(null);
        Institution ownerInst = institutionRepository != null && agreement.getOwnerInstitutionId() != null
                ? institutionRepository.findById(agreement.getOwnerInstitutionId()).orElse(null) : null;
        Institution partnerInst = institutionRepository != null && agreement.getPartnerInstitutionId() != null
                ? institutionRepository.findById(agreement.getPartnerInstitutionId()).orElse(null) : null;

        List<Booking> bookings = bookingRepository != null ? bookingRepository.findBySharingAgreementId(agreementId) : Collections.emptyList();

        List<UsageFeesResponseDto.UsageFeeItemDto> items = new ArrayList<>();
        long totalBookedMinutes = 0L;
        long totalUsedMinutes = 0L;
        BigDecimal totalEstimatedFee = BigDecimal.ZERO;
        BigDecimal totalActualFee = BigDecimal.ZERO;

        for (Booking b : bookings) {
            LocalDate bookingDate = b.getStartTime() != null ? b.getStartTime().toLocalDate() : null;
            if (startDate != null && bookingDate != null && bookingDate.isBefore(startDate)) continue;
            if (endDate != null && bookingDate != null && bookingDate.isAfter(endDate)) continue;

            long bookedMinutes = (b.getStartTime() != null && b.getEndTime() != null)
                    ? Duration.between(b.getStartTime(), b.getEndTime()).toMinutes() : 0L;
            BigDecimal bookedHours = BigDecimal.valueOf(bookedMinutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);

            BigDecimal estimatedFee = b.getEstimatedFee() != null ? b.getEstimatedFee()
                    : (sharingFeeService != null ? sharingFeeService.calculateEstimatedFee(b.getStartTime(), b.getEndTime(), agreement.getFeePerHour()) : BigDecimal.ZERO);

            Long usedMinutes = null;
            BigDecimal usedHours = null;
            BigDecimal actualFee = null;

            if ("COMPLETED".equalsIgnoreCase(b.getStatus())) {
                if (utilizationRepository != null) {
                    List<Utilization> records = utilizationRepository.findByBookingId(b.getId());
                    if (!records.isEmpty()) {
                        long totalM = 0L;
                        for (Utilization u : records) {
                            if (u.getStartTime() != null && u.getEndTime() != null) {
                                totalM += Duration.between(u.getStartTime(), u.getEndTime()).toMinutes();
                            }
                        }
                        usedMinutes = totalM;
                    }
                }
                if (usedMinutes == null) {
                    usedMinutes = bookedMinutes;
                }
                usedHours = BigDecimal.valueOf(usedMinutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
                actualFee = b.getActualFee() != null ? b.getActualFee()
                        : (sharingFeeService != null ? sharingFeeService.calculateActualFee(bookedMinutes, usedMinutes, agreement.getFeePerHour()) : BigDecimal.ZERO);
            }

            totalBookedMinutes += bookedMinutes;
            totalEstimatedFee = totalEstimatedFee.add(estimatedFee);
            if (usedMinutes != null) {
                totalUsedMinutes += usedMinutes;
            }
            if (actualFee != null) {
                totalActualFee = totalActualFee.add(actualFee);
            }

            items.add(UsageFeesResponseDto.UsageFeeItemDto.builder()
                    .bookingId(b.getId())
                    .bookingDate(bookingDate)
                    .startTime(b.getStartTime())
                    .endTime(b.getEndTime())
                    .bookedMinutes(bookedMinutes)
                    .bookedHours(bookedHours)
                    .usedMinutes(usedMinutes)
                    .usedHours(usedHours)
                    .feePerHour(b.getFeePerHour() != null ? b.getFeePerHour() : agreement.getFeePerHour())
                    .estimatedFee(estimatedFee)
                    .actualFee(actualFee)
                    .status(b.getStatus())
                    .purpose(b.getPurpose())
                    .build());
        }

        BigDecimal totalBookedHours = BigDecimal.valueOf(totalBookedMinutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
        BigDecimal totalUsedHours = BigDecimal.valueOf(totalUsedMinutes).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);

        return UsageFeesResponseDto.builder()
                .agreementId(agreementId)
                .equipmentId(agreement.getEquipmentId())
                .equipmentName(eq != null ? eq.getName() : "Equipment #" + agreement.getEquipmentId())
                .feePerHour(agreement.getFeePerHour())
                .ownerInstitutionId(agreement.getOwnerInstitutionId())
                .ownerInstitutionName(ownerInst != null ? ownerInst.getName() : "Institution #" + agreement.getOwnerInstitutionId())
                .partnerInstitutionId(agreement.getPartnerInstitutionId())
                .partnerInstitutionName(partnerInst != null ? partnerInst.getName() : "Institution #" + agreement.getPartnerInstitutionId())
                .agreementStartDate(agreement.getAgreementStartDate())
                .agreementEndDate(agreement.getAgreementEndDate())
                .items(items)
                .totalBookedMinutes(totalBookedMinutes)
                .totalBookedHours(totalBookedHours)
                .totalUsedMinutes(totalUsedMinutes)
                .totalUsedHours(totalUsedHours)
                .totalEstimatedFee(totalEstimatedFee.setScale(2, RoundingMode.HALF_UP))
                .totalActualFee(totalActualFee.setScale(2, RoundingMode.HALF_UP))
                .build();
    }

    @Transactional(readOnly = true)
    public SharedScheduleResponseDto getSharedSchedule(Long equipmentId, LocalDateTime start, LocalDateTime end, Long currentUserId) {
        Equipment equipment = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Equipment not found: " + equipmentId));

        User currentUser = currentUserId != null ? userRepository.findById(currentUserId).orElse(null) : null;
        boolean canViewPartnerDetails = false;
        if (currentUser != null) {
            boolean isOwner = Objects.equals(currentUser.getInstitutionId(), equipment.getInstitutionId());
            boolean isSystemAdmin = hasSystemAdminRole(currentUser);
            boolean isManagerOrAdmin = isInstitutionAdministrator(currentUser) || isLabManager(currentUser);
            canViewPartnerDetails = isSystemAdmin || (isOwner && isManagerOrAdmin);
        }

        LocalDateTime searchStart = start != null ? start : LocalDateTime.now();
        LocalDateTime searchEnd = end != null ? end : searchStart.plusDays(7);

        LocalDate startOfWeek = searchStart.toLocalDate().with(DayOfWeek.MONDAY);
        LocalDate endOfWeek = startOfWeek.plusDays(7);

        SharingListing listing = sharingListingRepository.findByEquipmentId(equipmentId).orElse(null);
        BigDecimal sharePercentage = listing != null && listing.getExternalSharePercentage() != null
                ? listing.getExternalSharePercentage() : BigDecimal.ZERO;

        long weeklyCapacityMinutes = calculateWeeklyCapacityMinutes(equipmentId, equipment.getInstitutionId());
        long weeklyShareLimitMinutes = BigDecimal.valueOf(weeklyCapacityMinutes)
                .multiply(sharePercentage)
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                .longValue();

        long externalMinutesUsed = 0L;
        List<Booking> allEquipmentBookings = bookingRepository != null ? bookingRepository.findByEquipmentId(equipmentId) : Collections.emptyList();
        for (Booking b : allEquipmentBookings) {
            if (b.getSharingAgreementId() == null || b.getStatus() == null) continue;
            if (!List.of("PENDING_APPROVAL", "CONFIRMED", "IN_USE", "COMPLETED").contains(b.getStatus().toUpperCase())) continue;
            if (b.getEndTime().toLocalDate().isBefore(startOfWeek) || b.getStartTime().toLocalDate().isAfter(endOfWeek.minusDays(1))) continue;

            LocalDateTime effectiveStart = b.getStartTime().isBefore(startOfWeek.atStartOfDay()) ? startOfWeek.atStartOfDay() : b.getStartTime();
            LocalDateTime effectiveEnd = b.getEndTime().isAfter(endOfWeek.atStartOfDay()) ? endOfWeek.atStartOfDay() : b.getEndTime();
            if (effectiveEnd.isAfter(effectiveStart)) {
                externalMinutesUsed += Duration.between(effectiveStart, effectiveEnd).toMinutes();
            }
        }

        BigDecimal percentageUsed = weeklyShareLimitMinutes > 0
                ? BigDecimal.valueOf(externalMinutesUsed).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(weeklyShareLimitMinutes), 1, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        String allowedWindows = null;
        if (currentUser != null && currentUser.getInstitutionId() != null) {
            List<SharingAgreement> agreements = agreementRepository.findByEquipmentIdOrderByCreatedAtDesc(equipmentId);
            for (SharingAgreement agr : agreements) {
                if ("ACTIVE".equalsIgnoreCase(agr.getStatus()) && Objects.equals(agr.getPartnerInstitutionId(), currentUser.getInstitutionId())) {
                    allowedWindows = agr.getAllowedHours();
                    break;
                }
            }
        }

        List<SharedScheduleResponseDto.SharedSlotDto> slots = new ArrayList<>();
        List<Booking> overlapping = bookingRepository != null
                ? bookingRepository.findOverlappingBookingsForEquipment(equipmentId, searchStart, searchEnd)
                : Collections.emptyList();

        for (Booking b : overlapping) {
            if (b.getStatus() == null || !List.of("PENDING", "PENDING_APPROVAL", "CONFIRMED", "IN_USE").contains(b.getStatus().toUpperCase())) {
                continue;
            }
            boolean isExternal = (b.getSharingAgreementId() != null);
            String partnerName = null;
            if (isExternal && canViewPartnerDetails) {
                SharingAgreement agr = agreementRepository.findById(b.getSharingAgreementId()).orElse(null);
                if (agr != null && agr.getPartnerInstitutionId() != null && institutionRepository != null) {
                    partnerName = institutionRepository.findById(agr.getPartnerInstitutionId()).map(Institution::getName).orElse(null);
                }
            }

            slots.add(SharedScheduleResponseDto.SharedSlotDto.builder()
                    .bookingId(b.getId())
                    .startTime(b.getStartTime())
                    .endTime(b.getEndTime())
                    .status(b.getStatus())
                    .isExternal(isExternal)
                    .partnerInstitutionName(partnerName)
                    .build());
        }

        if (waitlistRepository != null) {
            List<WaitlistEntry> holds = waitlistRepository.findByEquipmentIdAndStatusOrderByCreatedAtAsc(equipmentId, "OFFERED");
            LocalDateTime now = LocalDateTime.now();
            for (WaitlistEntry h : holds) {
                if (h.getExpiresAt() != null && h.getExpiresAt().isAfter(now)
                        && h.getRequestedStartTime() != null && h.getRequestedEndTime() != null
                        && h.getRequestedStartTime().isBefore(searchEnd) && h.getRequestedEndTime().isAfter(searchStart)) {
                    slots.add(SharedScheduleResponseDto.SharedSlotDto.builder()
                            .startTime(h.getRequestedStartTime())
                            .endTime(h.getRequestedEndTime())
                            .status("HELD")
                            .isExternal(false)
                            .build());
                }
            }
        }

        return SharedScheduleResponseDto.builder()
                .equipmentId(equipmentId)
                .equipmentName(equipment.getName())
                .weeklyShareLimitMinutes(weeklyShareLimitMinutes)
                .weeklyExternalMinutesUsed(externalMinutesUsed)
                .weeklySharePercentage(sharePercentage)
                .percentageUsed(percentageUsed)
                .allowedBookingWindows(allowedWindows)
                .slots(slots)
                .build();
    }

    private long calculateWeeklyCapacityMinutes(Long equipmentId, Long institutionId) {
        if (operatingHoursRepository != null) {
            List<EquipmentOperatingHours> hours = operatingHoursRepository.findByEquipmentIdOrderByDayOfWeekAsc(equipmentId);
            if (hours.isEmpty() && institutionId != null) {
                hours = operatingHoursRepository.findByInstitutionIdAndEquipmentIdIsNullOrderByDayOfWeekAsc(institutionId);
            }
            if (!hours.isEmpty()) {
                long totalMinutes = 0L;
                for (EquipmentOperatingHours h : hours) {
                    if (h.getIsClosed() != null && h.getIsClosed()) continue;
                    if (h.getOpenTime() != null && h.getCloseTime() != null && h.getCloseTime().isAfter(h.getOpenTime())) {
                        totalMinutes += Duration.between(h.getOpenTime(), h.getCloseTime()).toMinutes();
                    }
                }
                if (totalMinutes > 0) return totalMinutes;
            }
        }
        return 7L * 24L * 60L;
    }

    private boolean isInstitutionAdministrator(User user) {
        if (user == null || user.getInstitutionId() == null) return false;
        if (userRoleRepository != null && roleRepository != null) {
            Role adminRole = roleRepository.findByName("INSTITUTION_ADMIN").orElse(null);
            if (adminRole != null && userRoleRepository.existsByUserIdAndRoleId(user.getId(), adminRole.getId())) {
                return true;
            }
        }
        return user.getMembershipApproved() != null && user.getMembershipApproved()
                && "INSTITUTION_ADMIN".equalsIgnoreCase(user.getRequestedRole());
    }

    private boolean isLabManager(User user) {
        if (user == null) return false;
        if (userRoleRepository != null && roleRepository != null) {
            Role mgrRole = roleRepository.findByName("LAB_MANAGER").orElse(null);
            if (mgrRole != null && userRoleRepository.existsByUserIdAndRoleId(user.getId(), mgrRole.getId())) {
                return true;
            }
        }
        return "LAB_MANAGER".equalsIgnoreCase(user.getRequestedRole());
    }

    private boolean hasSystemAdminRole(User user) {
        if (user == null) return false;
        if (userRoleRepository != null && roleRepository != null) {
            Role sysRole = roleRepository.findByName("SYSTEM_ADMIN").orElse(null);
            if (sysRole != null && userRoleRepository.existsByUserIdAndRoleId(user.getId(), sysRole.getId())) {
                return true;
            }
        }
        return user.getInstitutionId() == null || "SYSTEM_ADMIN".equalsIgnoreCase(user.getRequestedRole());
    }

    private boolean isInstitutionAdministratorOrSystemAdmin(User user) {
        return isInstitutionAdministrator(user) || hasSystemAdminRole(user);
    }

    private boolean requesterInstitutionMatches(User reviewer, SharingAccessRequest request) {
        return reviewer != null && request != null && reviewer.getInstitutionId() != null
                && Objects.equals(reviewer.getInstitutionId(), request.getRequestingInstitutionId());
    }

    private boolean isOpenStatus(String status) {
        return status != null && ("PENDING".equalsIgnoreCase(status) || "FORWARDED".equalsIgnoreCase(status));
    }
}
