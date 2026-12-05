package com.labresource.platform.maintenance.service;

import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.maintenance.dto.MaintenanceRequestDto;
import com.labresource.platform.maintenance.entity.MaintenanceRequest;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.repository.MaintenanceRequestRepository;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class MaintenanceRequestService {

    private static final Set<String> VALID_PRIORITIES = Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL");

    private final MaintenanceRequestRepository requestRepository;
    private final EquipmentRepository equipmentRepository;
    private final UserRepository userRepository;
    private final WorkOrderService workOrderService;

    public MaintenanceRequestService(
            MaintenanceRequestRepository requestRepository,
            EquipmentRepository equipmentRepository,
            UserRepository userRepository,
            WorkOrderService workOrderService) {
        this.requestRepository = requestRepository;
        this.equipmentRepository = equipmentRepository;
        this.userRepository = userRepository;
        this.workOrderService = workOrderService;
    }

    @Transactional
    public MaintenanceRequestDto submitRequest(Long equipmentId, Long userId, String title, String description, String priority) {
        if (equipmentId == null) throw new IllegalArgumentException("Equipment ID is required");
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Title is required");
        if (description == null || description.isBlank()) throw new IllegalArgumentException("Description is required");

        String normalizedPriority = (priority == null || priority.isBlank()) ? "MEDIUM" : priority.trim().toUpperCase();
        if (!VALID_PRIORITIES.contains(normalizedPriority)) {
            throw new IllegalArgumentException("Invalid priority: " + priority);
        }

        Equipment eq = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + equipmentId));

        MaintenanceRequest req = new MaintenanceRequest();
        req.setEquipmentId(equipmentId);
        req.setInstitutionId(eq.getInstitutionId());
        req.setRequestedBy(userId);
        req.setTitle(title.trim());
        req.setDescription(description.trim());
        req.setPriority(normalizedPriority);
        req.setStatus("PENDING");
        req.setCreatedAt(LocalDateTime.now());

        return toDto(requestRepository.save(req));
    }

    @Transactional(readOnly = true)
    public List<MaintenanceRequestDto> getPersonalRequests(Long userId, String status, Long equipmentId, String priority, int page, int size) {
        List<MaintenanceRequest> list = requestRepository.findByRequestedByOrderByCreatedAtDesc(userId);
        return filterAndPaginate(list, status, equipmentId, priority, page, size);
    }

    @Transactional(readOnly = true)
    public List<MaintenanceRequestDto> getInstitutionRequests(Long institutionId, String status, Long equipmentId, String priority, int page, int size) {
        List<MaintenanceRequest> list = requestRepository.findByInstitutionIdOrderByCreatedAtDesc(institutionId);
        return filterAndPaginate(list, status, equipmentId, priority, page, size);
    }

    @Transactional
    public MaintenanceRequestDto approveRequest(Long requestId, Long managerId, Long managerInstitutionId, String remarks) {
        MaintenanceRequest req = requestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Maintenance request not found: " + requestId));

        if (!Objects.equals(req.getInstitutionId(), managerInstitutionId)) {
            throw new SecurityException("Lab Manager can only review requests for their own institution");
        }
        if (!"PENDING".equalsIgnoreCase(req.getStatus())) {
            throw new IllegalStateException("Only PENDING requests can be approved");
        }

        req.setStatus("APPROVED");
        req.setReviewedBy(managerId);
        req.setReviewedAt(LocalDateTime.now());
        req.setReviewRemarks(remarks != null ? remarks.trim() : null);

        WorkOrder wo = workOrderService.createWorkOrder(
                req.getEquipmentId(),
                req.getInstitutionId(),
                "CORRECTIVE",
                req.getPriority(),
                req.getTitle(),
                req.getDescription(),
                req.getId(),
                null,
                managerId,
                null
        );
        req.setWorkOrderId(wo.getId());
        return toDto(requestRepository.save(req));
    }

    @Transactional
    public MaintenanceRequestDto rejectRequest(Long requestId, Long managerId, Long managerInstitutionId, String remarks) {
        if (remarks == null || remarks.isBlank()) {
            throw new IllegalArgumentException("Rejection remarks are required");
        }
        MaintenanceRequest req = requestRepository.findById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("Maintenance request not found: " + requestId));

        if (!Objects.equals(req.getInstitutionId(), managerInstitutionId)) {
            throw new SecurityException("Lab Manager can only review requests for their own institution");
        }
        if (!"PENDING".equalsIgnoreCase(req.getStatus())) {
            throw new IllegalStateException("Only PENDING requests can be rejected");
        }

        req.setStatus("REJECTED");
        req.setReviewedBy(managerId);
        req.setReviewedAt(LocalDateTime.now());
        req.setReviewRemarks(remarks.trim());
        return toDto(requestRepository.save(req));
    }

    private List<MaintenanceRequestDto> filterAndPaginate(
            List<MaintenanceRequest> list, String status, Long equipmentId, String priority, int page, int size) {
        List<MaintenanceRequest> filtered = list.stream()
                .filter(r -> status == null || status.isBlank() || status.equalsIgnoreCase(r.getStatus()))
                .filter(r -> equipmentId == null || equipmentId.equals(r.getEquipmentId()))
                .filter(r -> priority == null || priority.isBlank() || priority.equalsIgnoreCase(r.getPriority()))
                .toList();

        int fromIdx = Math.max(0, page) * Math.max(1, size);
        if (fromIdx >= filtered.size()) return Collections.emptyList();
        int toIdx = Math.min(fromIdx + Math.max(1, size), filtered.size());
        return filtered.subList(fromIdx, toIdx).stream().map(this::toDto).toList();
    }

    private MaintenanceRequestDto toDto(MaintenanceRequest req) {
        Equipment eq = equipmentRepository.findById(req.getEquipmentId()).orElse(null);
        String requesterName = userName(req.getRequestedBy());
        String reviewerName = req.getReviewedBy() != null ? userName(req.getReviewedBy()) : null;

        return MaintenanceRequestDto.builder()
                .id(req.getId())
                .equipmentId(req.getEquipmentId())
                .equipmentName(eq != null ? eq.getName() : "Equipment #" + req.getEquipmentId())
                .assetTag(eq != null ? eq.getAssetTag() : null)
                .institutionId(req.getInstitutionId())
                .requestedBy(req.getRequestedBy())
                .requesterName(requesterName)
                .title(req.getTitle())
                .description(req.getDescription())
                .priority(req.getPriority())
                .status(req.getStatus())
                .reviewedBy(req.getReviewedBy())
                .reviewerName(reviewerName)
                .reviewedAt(req.getReviewedAt())
                .reviewRemarks(req.getReviewRemarks())
                .workOrderId(req.getWorkOrderId())
                .createdAt(req.getCreatedAt())
                .build();
    }

    private String userName(Long userId) {
        if (userId == null) return null;
        return userRepository.findById(userId)
                .map(u -> (u.getFullName() != null && !u.getFullName().isBlank()) ? u.getFullName() : u.getEmail())
                .orElse("User #" + userId);
    }
}

