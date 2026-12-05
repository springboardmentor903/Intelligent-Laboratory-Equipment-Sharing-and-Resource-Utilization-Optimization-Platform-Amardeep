package com.labresource.platform.maintenance.service;

import com.labresource.platform.booking.entity.Booking;
import com.labresource.platform.booking.entity.BookingAuditLog;
import com.labresource.platform.booking.event.BookingReleasedEvent;
import com.labresource.platform.booking.repository.BookingAuditLogRepository;
import com.labresource.platform.booking.repository.BookingRepository;
import com.labresource.platform.booking.waitlist.entity.WaitlistEntry;
import com.labresource.platform.booking.waitlist.repository.WaitlistRepository;
import com.labresource.platform.calibration.entity.CalibrationRecord;
import com.labresource.platform.calibration.service.CalibrationRecordService;
import com.labresource.platform.notification.service.NotificationService;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.event.EquipmentStatusChangedEvent;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.maintenance.dto.MyTasksResponseDto;
import com.labresource.platform.maintenance.dto.StartPreviewResponseDto;
import com.labresource.platform.maintenance.dto.TechnicianWorkloadDto;
import com.labresource.platform.maintenance.dto.WorkOrderDto;
import com.labresource.platform.maintenance.entity.PreventiveSchedule;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.entity.WorkOrderServiceLog;
import com.labresource.platform.maintenance.repository.PreventiveScheduleRepository;
import com.labresource.platform.maintenance.repository.WorkOrderRepository;
import com.labresource.platform.maintenance.repository.WorkOrderServiceLogRepository;
import com.labresource.platform.user.entity.Role;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.RoleRepository;
import com.labresource.platform.user.repository.UserRepository;
import com.labresource.platform.user.repository.UserRoleRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class WorkOrderService {

    private static final List<String> CANCELLABLE_BOOKING_STATUSES = List.of("PENDING_APPROVAL", "CONFIRMED");

    private final WorkOrderRepository workOrderRepository;
    private final WorkOrderServiceLogRepository serviceLogRepository;
    private final EquipmentRepository equipmentRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RoleRepository roleRepository;
    private final BookingRepository bookingRepository;
    private final BookingAuditLogRepository bookingAuditLogRepository;
    private final WaitlistRepository waitlistRepository;
    private final PreventiveScheduleRepository scheduleRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final CalibrationRecordService calibrationRecordService;

    @Autowired(required = false)
    private NotificationService notificationService;

    public WorkOrderService(
            WorkOrderRepository workOrderRepository,
            WorkOrderServiceLogRepository serviceLogRepository,
            EquipmentRepository equipmentRepository,
            UserRepository userRepository,
            UserRoleRepository userRoleRepository,
            RoleRepository roleRepository,
            BookingRepository bookingRepository,
            BookingAuditLogRepository bookingAuditLogRepository,
            WaitlistRepository waitlistRepository,
            PreventiveScheduleRepository scheduleRepository,
            ApplicationEventPublisher eventPublisher) {
        this(workOrderRepository, serviceLogRepository, equipmentRepository, userRepository,
                userRoleRepository, roleRepository, bookingRepository, bookingAuditLogRepository,
                waitlistRepository, scheduleRepository, eventPublisher, null);
    }

    @Autowired
    public WorkOrderService(
            WorkOrderRepository workOrderRepository,
            WorkOrderServiceLogRepository serviceLogRepository,
            EquipmentRepository equipmentRepository,
            UserRepository userRepository,
            UserRoleRepository userRoleRepository,
            RoleRepository roleRepository,
            BookingRepository bookingRepository,
            BookingAuditLogRepository bookingAuditLogRepository,
            WaitlistRepository waitlistRepository,
            PreventiveScheduleRepository scheduleRepository,
            ApplicationEventPublisher eventPublisher,
            CalibrationRecordService calibrationRecordService) {
        this.workOrderRepository = workOrderRepository;
        this.serviceLogRepository = serviceLogRepository;
        this.equipmentRepository = equipmentRepository;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.roleRepository = roleRepository;
        this.bookingRepository = bookingRepository;
        this.bookingAuditLogRepository = bookingAuditLogRepository;
        this.waitlistRepository = waitlistRepository;
        this.scheduleRepository = scheduleRepository;
        this.eventPublisher = eventPublisher;
        this.calibrationRecordService = calibrationRecordService;
    }

    @Transactional
    public WorkOrder createWorkOrder(
            Long equipmentId, Long institutionId, String type, String priority,
            String title, String description, Long requestId, Long scheduleId,
            Long createdBy, LocalDate scheduledDate) {
        int year = LocalDate.now().getYear();
        String prefix = "WO-" + year + "-";
        long seq = workOrderRepository.countByWorkOrderNumberStartingWith(prefix) + 1;
        String woNumber = String.format("%s%06d", prefix, seq);

        WorkOrder wo = new WorkOrder();
        wo.setWorkOrderNumber(woNumber);
        wo.setEquipmentId(equipmentId);
        wo.setInstitutionId(institutionId);
        wo.setType(type != null ? type.toUpperCase() : "CORRECTIVE");
        wo.setStatus("OPEN");
        wo.setPriority(priority != null ? priority.toUpperCase() : "MEDIUM");
        wo.setTitle(title);
        wo.setDescription(description);
        wo.setRequestId(requestId);
        wo.setScheduleId(scheduleId);
        wo.setCreatedBy(createdBy);
        wo.setScheduledDate(scheduledDate != null ? scheduledDate : LocalDate.now());
        wo.setCreatedAt(LocalDateTime.now());
        wo.setUpdatedAt(LocalDateTime.now());

        WorkOrder saved = workOrderRepository.save(wo);
        logAction(saved.getId(), createdBy, "CREATED", null, "OPEN",
                "Work order created (" + saved.getType() + ")");
        return saved;
    }

    @Transactional(readOnly = true)
    public List<WorkOrderDto> listWorkOrders(
            Long institutionId, Long technicianFilterId, String status, String type,
            String priority, Long equipmentId, Long scheduleId, String sortBy, String sortDir, int page, int size) {
        List<WorkOrder> all = technicianFilterId != null
                ? workOrderRepository.findByAssignedTechnicianIdOrderByCreatedAtDesc(technicianFilterId)
                : workOrderRepository.findByInstitutionIdOrderByCreatedAtDesc(institutionId);

        List<WorkOrder> filtered = all.stream()
                .filter(w -> institutionId == null || institutionId.equals(w.getInstitutionId()))
                .filter(w -> status == null || status.isBlank() || status.equalsIgnoreCase(w.getStatus()))
                .filter(w -> type == null || type.isBlank() || type.equalsIgnoreCase(w.getType()))
                .filter(w -> priority == null || priority.isBlank() || priority.equalsIgnoreCase(w.getPriority()))
                .filter(w -> equipmentId == null || equipmentId.equals(w.getEquipmentId()))
                .filter(w -> scheduleId == null || scheduleId.equals(w.getScheduleId()))
                .toList();

        List<WorkOrder> mutable = new ArrayList<>(filtered);
        Comparator<WorkOrder> comp = switch (sortBy != null ? sortBy : "createdAt") {
            case "scheduledDate" -> Comparator.comparing(WorkOrder::getScheduledDate, Comparator.nullsLast(Comparator.naturalOrder()));
            case "priority" -> Comparator.comparing(WorkOrder::getPriority, String.CASE_INSENSITIVE_ORDER);
            case "status" -> Comparator.comparing(WorkOrder::getStatus, String.CASE_INSENSITIVE_ORDER);
            case "workOrderNumber" -> Comparator.comparing(WorkOrder::getWorkOrderNumber, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(WorkOrder::getCreatedAt);
        };
        if (!"asc".equalsIgnoreCase(sortDir)) comp = comp.reversed();
        mutable.sort(comp);

        int fromIdx = Math.max(0, page) * Math.max(1, size);
        if (fromIdx >= mutable.size()) return Collections.emptyList();
        int toIdx = Math.min(fromIdx + Math.max(1, size), mutable.size());
        return mutable.subList(fromIdx, toIdx).stream().map(w -> toDto(w, false)).toList();
    }

    @Transactional(readOnly = true)
    public WorkOrderDto getWorkOrder(Long workOrderId) {
        WorkOrder wo = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + workOrderId));
        return toDto(wo, true);
    }

    @Transactional
    public WorkOrderDto assignTechnician(Long workOrderId, Long technicianId, Long managerId, Long managerInstitutionId) {
        if (technicianId == null) throw new IllegalArgumentException("Technician ID is required");

        WorkOrder wo = workOrderRepository.findByIdForUpdate(workOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + workOrderId));

        if (!Objects.equals(wo.getInstitutionId(), managerInstitutionId)) {
            throw new SecurityException("Lab Manager can only manage work orders for their own institution");
        }
        if ("COMPLETED".equalsIgnoreCase(wo.getStatus()) || "CANCELLED".equalsIgnoreCase(wo.getStatus())) {
            throw new IllegalStateException("Cannot assign technician to a " + wo.getStatus() + " work order");
        }

        User tech = userRepository.findById(technicianId)
                .orElseThrow(() -> new IllegalArgumentException("Technician not found: " + technicianId));
        if (!Objects.equals(tech.getInstitutionId(), wo.getInstitutionId())) {
            throw new IllegalArgumentException("Technician must belong to the same institution as the equipment");
        }
        boolean isTechRole = userRoleRepository.findByUserId(technicianId).stream()
                .map(ur -> roleRepository.findById(ur.getRoleId()))
                .flatMap(Optional::stream)
                .map(Role::getName)
                .anyMatch("LAB_TECHNICIAN"::equalsIgnoreCase);
        if (!isTechRole && !"LAB_TECHNICIAN".equalsIgnoreCase(tech.getRequestedRole())) {
            throw new IllegalArgumentException("Assigned user must have the LAB_TECHNICIAN role");
        }

        String prevStatus = wo.getStatus();
        boolean wasAssigned = wo.getAssignedTechnicianId() != null;
        wo.setAssignedTechnicianId(technicianId);
        if ("OPEN".equalsIgnoreCase(wo.getStatus())) {
            wo.setStatus("ASSIGNED");
        }
        wo.setUpdatedAt(LocalDateTime.now());
        WorkOrder saved = workOrderRepository.save(wo);

        logAction(saved.getId(), managerId, wasAssigned ? "REASSIGNED" : "ASSIGNED",
                prevStatus, saved.getStatus(), "Assigned to " + userName(technicianId));
        return toDto(saved, true);
    }

    @Transactional(readOnly = true)
    public StartPreviewResponseDto previewStart(Long workOrderId, LocalDateTime expectedEndTime) {
        WorkOrder wo = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + workOrderId));
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime end = expectedEndTime != null ? expectedEndTime : now.plusHours(4);

        List<Booking> overlapping = bookingRepository.findByEquipmentIdAndStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
                wo.getEquipmentId(), CANCELLABLE_BOOKING_STATUSES, end, now);

        Equipment eq = equipmentRepository.findById(wo.getEquipmentId()).orElse(null);
        String eqName = eq != null ? eq.getName() : "Equipment #" + wo.getEquipmentId();

        List<StartPreviewResponseDto.AffectedBookingDto> affected = overlapping.stream().map(b ->
                StartPreviewResponseDto.AffectedBookingDto.builder()
                        .bookingId(b.getId())
                        .equipmentId(b.getEquipmentId())
                        .equipmentName(eqName)
                        .userId(b.getUserId())
                        .userName(userName(b.getUserId()))
                        .startTime(b.getStartTime())
                        .endTime(b.getEndTime())
                        .status(b.getStatus())
                        .build()
        ).toList();

        return StartPreviewResponseDto.builder()
                .workOrderId(workOrderId)
                .equipmentId(wo.getEquipmentId())
                .equipmentName(eqName)
                .maintenanceStart(now)
                .expectedEndTime(end)
                .affectedBookingCount(affected.size())
                .affectedBookings(affected)
                .build();
    }

    @Transactional
    public WorkOrderDto startWorkOrder(Long workOrderId, LocalDateTime expectedEndTime, Long actorId, boolean isManager) {
        WorkOrder wo = workOrderRepository.findByIdForUpdate(workOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + workOrderId));

        if (!isManager && !Objects.equals(wo.getAssignedTechnicianId(), actorId)) {
            throw new SecurityException("Only the assigned Lab Technician or Lab Manager can start this work order");
        }
        if (!"OPEN".equalsIgnoreCase(wo.getStatus()) && !"ASSIGNED".equalsIgnoreCase(wo.getStatus())) {
            throw new IllegalStateException("Work order cannot be started from status " + wo.getStatus());
        }

        LocalDateTime now = LocalDateTime.now();
        if (expectedEndTime == null || !expectedEndTime.isAfter(now)) {
            throw new IllegalArgumentException("Expected maintenance end time must be in the future");
        }

        String prevStatus = wo.getStatus();
        wo.setStatus("IN_PROGRESS");
        wo.setDowntimeStart(now);
        wo.setExpectedEndTime(expectedEndTime);
        wo.setUpdatedAt(now);
        WorkOrder saved = workOrderRepository.save(wo);

        // Move equipment to UNDER_MAINTENANCE
        Equipment eq = equipmentRepository.findById(wo.getEquipmentId())
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found"));
        eq.setStatus("UNDER_MAINTENANCE");
        equipmentRepository.save(eq);
        eventPublisher.publishEvent(new EquipmentStatusChangedEvent(eq.getId()));

        // Cancel overlapping PENDING_APPROVAL / CONFIRMED bookings and expire waitlist offers
        cancelOverlappingBookingsAndExpireOffers(wo.getEquipmentId(), now, expectedEndTime, actorId);

        logAction(saved.getId(), actorId, "STARTED", prevStatus, "IN_PROGRESS",
                "Maintenance started; expected end: " + expectedEndTime);
        return toDto(saved, true);
    }

    @Transactional
    public WorkOrderDto extendWorkOrder(Long workOrderId, LocalDateTime newExpectedEndTime, Long actorId, boolean isManager) {
        WorkOrder wo = workOrderRepository.findByIdForUpdate(workOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + workOrderId));

        if (!isManager && !Objects.equals(wo.getAssignedTechnicianId(), actorId)) {
            throw new SecurityException("Only the assigned Lab Technician or Lab Manager can extend this work order");
        }
        if (!"IN_PROGRESS".equalsIgnoreCase(wo.getStatus())) {
            throw new IllegalStateException("Only IN_PROGRESS work orders can be extended");
        }
        if (newExpectedEndTime == null || (wo.getExpectedEndTime() != null && !newExpectedEndTime.isAfter(wo.getExpectedEndTime()))) {
            throw new IllegalArgumentException("New expected end time must be after the current expected end time");
        }

        LocalDateTime windowStart = wo.getExpectedEndTime() != null ? wo.getExpectedEndTime() : LocalDateTime.now();
        wo.setExpectedEndTime(newExpectedEndTime);
        wo.setUpdatedAt(LocalDateTime.now());
        WorkOrder saved = workOrderRepository.save(wo);

        cancelOverlappingBookingsAndExpireOffers(wo.getEquipmentId(), windowStart, newExpectedEndTime, actorId);

        logAction(saved.getId(), actorId, "EXTENDED", "IN_PROGRESS", "IN_PROGRESS",
                "Extended expected end time to " + newExpectedEndTime);
        return toDto(saved, true);
    }

    @Transactional
    public WorkOrderDto completeWorkOrder(Long workOrderId, String resolutionNotes, BigDecimal cost, Long actorId, boolean isManager) {
        return completeWorkOrder(workOrderId, resolutionNotes, cost, actorId, isManager, null, null, null, null);
    }

    @Transactional
    public WorkOrderDto completeWorkOrder(
            Long workOrderId,
            String resolutionNotes,
            BigDecimal cost,
            Long actorId,
            boolean isManager,
            LocalDate calibrationDate,
            LocalDate nextDueDate,
            String calibrationResult,
            String calibrationNotes) {
        if (resolutionNotes == null || resolutionNotes.isBlank()) {
            throw new IllegalArgumentException("Resolution notes are required to complete a work order");
        }
        WorkOrder wo = workOrderRepository.findByIdForUpdate(workOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + workOrderId));

        if (!isManager && !Objects.equals(wo.getAssignedTechnicianId(), actorId)) {
            throw new SecurityException("Only the assigned Lab Technician or Lab Manager can complete this work order");
        }
        if (!"IN_PROGRESS".equalsIgnoreCase(wo.getStatus())) {
            throw new IllegalStateException("Only IN_PROGRESS work orders can be completed");
        }

        LocalDateTime now = LocalDateTime.now();
        wo.setStatus("COMPLETED");
        wo.setDowntimeEnd(now);
        long mins = wo.getDowntimeStart() != null ? Math.max(0L, Duration.between(wo.getDowntimeStart(), now).toMinutes()) : 0L;
        wo.setDowntimeMinutes(mins);
        wo.setResolutionNotes(resolutionNotes.trim());
        wo.setCost(cost);
        wo.setUpdatedAt(now);
        WorkOrder saved = workOrderRepository.save(wo);

        Long createdCalibrationId = null;
        boolean hasCalibrationData = calibrationDate != null || nextDueDate != null || (calibrationResult != null && !calibrationResult.isBlank());
        if ("CALIBRATION".equalsIgnoreCase(saved.getType()) && hasCalibrationData && calibrationRecordService != null) {
            CalibrationRecord cal = new CalibrationRecord();
            cal.setCalibrationDate(calibrationDate != null ? calibrationDate : now.toLocalDate());
            cal.setNextDueDate(nextDueDate);
            cal.setResult(calibrationResult);
            cal.setNotes(calibrationNotes);
            CalibrationRecord created = calibrationRecordService.create(saved.getEquipmentId(), cal);
            createdCalibrationId = created.getId();
        }

        restoreEquipmentIfNoOtherInProgress(wo.getEquipmentId(), wo.getId());
        updateScheduleOnFinish(wo.getScheduleId(), now.toLocalDate(), true);

        logAction(saved.getId(), actorId, "COMPLETED", "IN_PROGRESS", "COMPLETED",
                "Completed: " + resolutionNotes.trim());
        WorkOrderDto dto = toDto(saved, true);
        dto.setCalibrationRecordId(createdCalibrationId);
        return dto;
    }

    @Transactional
    public WorkOrderDto cancelWorkOrder(Long workOrderId, String reason, Long managerId, Long managerInstitutionId) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Cancellation reason is required");
        }
        WorkOrder wo = workOrderRepository.findByIdForUpdate(workOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + workOrderId));

        if (!Objects.equals(wo.getInstitutionId(), managerInstitutionId)) {
            throw new SecurityException("Lab Manager can only cancel work orders for their own institution");
        }
        if ("COMPLETED".equalsIgnoreCase(wo.getStatus()) || "CANCELLED".equalsIgnoreCase(wo.getStatus())) {
            throw new IllegalStateException("Work order is already " + wo.getStatus());
        }

        String prevStatus = wo.getStatus();
        LocalDateTime now = LocalDateTime.now();
        wo.setStatus("CANCELLED");
        wo.setCancellationReason(reason.trim());
        if ("IN_PROGRESS".equalsIgnoreCase(prevStatus)) {
            wo.setDowntimeEnd(now);
            long mins = wo.getDowntimeStart() != null ? Math.max(0L, Duration.between(wo.getDowntimeStart(), now).toMinutes()) : 0L;
            wo.setDowntimeMinutes(mins);
            restoreEquipmentIfNoOtherInProgress(wo.getEquipmentId(), wo.getId());
        }
        wo.setUpdatedAt(now);
        WorkOrder saved = workOrderRepository.save(wo);

        updateScheduleOnFinish(wo.getScheduleId(), now.toLocalDate(), false);

        logAction(saved.getId(), managerId, "CANCELLED", prevStatus, "CANCELLED",
                "Cancelled: " + reason.trim());
        return toDto(saved, true);
    }

    @Transactional
    public WorkOrderDto addServiceLogNote(Long workOrderId, Long actorId, String notes, boolean isManager) {
        if (notes == null || notes.isBlank()) {
            throw new IllegalArgumentException("Service log note cannot be empty");
        }
        WorkOrder wo = workOrderRepository.findById(workOrderId)
                .orElseThrow(() -> new IllegalArgumentException("Work order not found: " + workOrderId));

        if (!isManager && !Objects.equals(wo.getAssignedTechnicianId(), actorId)) {
            throw new SecurityException("Only the Lab Manager or assigned Lab Technician can add notes");
        }
        logAction(workOrderId, actorId, "NOTE", wo.getStatus(), wo.getStatus(), notes.trim());
        return toDto(wo, true);
    }

    private void cancelOverlappingBookingsAndExpireOffers(Long equipmentId, LocalDateTime start, LocalDateTime end, Long actorId) {
        List<Booking> overlapping = bookingRepository.findByEquipmentIdAndStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
                equipmentId, CANCELLABLE_BOOKING_STATUSES, end, start);

        String actorEmail = userRepository.findById(actorId).map(User::getEmail).orElse("system");
        for (Booking b : overlapping) {
            String prev = b.getStatus();
            b.setStatus("CANCELLED");
            b.setCancellationReason("Equipment under maintenance");
            bookingRepository.save(b);
            bookingAuditLogRepository.save(new BookingAuditLog(
                    b.getId(), "CANCELLED_MAINTENANCE", prev, "CANCELLED", actorEmail));
            if (notificationService != null) {
                notificationService.createNotification(
                        b.getUserId(),
                        "BOOKING_CANCELLED_MAINTENANCE",
                        "Booking Cancelled Due to Maintenance",
                        "Your booking #" + b.getId() + " was cancelled because the equipment is under maintenance.",
                        "BOOKING",
                        b.getId(),
                        true
                );
            }
            eventPublisher.publishEvent(new BookingReleasedEvent(b.getEquipmentId(), b.getStartTime(), b.getEndTime()));
        }

        // Expire open waitlist offers overlapping maintenance period
        List<WaitlistEntry> offered = waitlistRepository.findByEquipmentIdAndStatusOrderByCreatedAtAsc(equipmentId, "OFFERED");
        for (WaitlistEntry w : offered) {
            if (w.getRequestedStartTime().isBefore(end) && w.getRequestedEndTime().isAfter(start)) {
                w.setStatus("EXPIRED");
                waitlistRepository.save(w);
            }
        }
    }

    private void restoreEquipmentIfNoOtherInProgress(Long equipmentId, Long currentWorkOrderId) {
        boolean otherInProgress = workOrderRepository.existsByEquipmentIdAndStatusAndIdNot(
                equipmentId, "IN_PROGRESS", currentWorkOrderId);
        if (!otherInProgress) {
            equipmentRepository.findById(equipmentId).ifPresent(eq -> {
                if ("UNDER_MAINTENANCE".equalsIgnoreCase(eq.getStatus())) {
                    eq.setStatus("AVAILABLE");
                    equipmentRepository.save(eq);
                    eventPublisher.publishEvent(new EquipmentStatusChangedEvent(eq.getId()));
                }
            });
        }
    }

    private void updateScheduleOnFinish(Long scheduleId, LocalDate date, boolean completed) {
        if (scheduleId == null) return;
        scheduleRepository.findById(scheduleId).ifPresent(schedule -> {
            if (completed) {
                schedule.setLastCompletedDate(date);
            }
            int days = schedule.getRepeatPeriodDays() != null ? schedule.getRepeatPeriodDays() : 30;
            schedule.setNextDueDate(date.plusDays(days));
            schedule.setUpdatedAt(LocalDateTime.now());
            scheduleRepository.save(schedule);
        });
    }

    private void logAction(Long workOrderId, Long actorId, String action, String prevStatus, String newStatus, String notes) {
        WorkOrderServiceLog log = new WorkOrderServiceLog();
        log.setWorkOrderId(workOrderId);
        log.setActorId(actorId);
        log.setActorName(actorId != null ? userName(actorId) : "System Scheduler");
        log.setAction(action);
        log.setPreviousStatus(prevStatus);
        log.setNewStatus(newStatus);
        log.setNotes(notes);
        log.setCreatedAt(LocalDateTime.now());
        serviceLogRepository.save(log);
    }

    private WorkOrderDto toDto(WorkOrder wo, boolean includeLogs) {
        Equipment eq = equipmentRepository.findById(wo.getEquipmentId()).orElse(null);
        List<WorkOrderDto.ServiceLogDto> logs = includeLogs
                ? serviceLogRepository.findByWorkOrderIdOrderByCreatedAtAsc(wo.getId()).stream()
                .map(l -> WorkOrderDto.ServiceLogDto.builder()
                        .id(l.getId())
                        .actorId(l.getActorId())
                        .actorName(l.getActorName())
                        .action(l.getAction())
                        .previousStatus(l.getPreviousStatus())
                        .newStatus(l.getNewStatus())
                        .notes(l.getNotes())
                        .createdAt(l.getCreatedAt())
                        .build()).toList()
                : null;

        return WorkOrderDto.builder()
                .id(wo.getId())
                .workOrderNumber(wo.getWorkOrderNumber())
                .equipmentId(wo.getEquipmentId())
                .equipmentName(eq != null ? eq.getName() : "Equipment #" + wo.getEquipmentId())
                .assetTag(eq != null ? eq.getAssetTag() : null)
                .institutionId(wo.getInstitutionId())
                .type(wo.getType())
                .status(wo.getStatus())
                .priority(wo.getPriority())
                .title(wo.getTitle())
                .description(wo.getDescription())
                .requestId(wo.getRequestId())
                .scheduleId(wo.getScheduleId())
                .assignedTechnicianId(wo.getAssignedTechnicianId())
                .assignedTechnicianName(wo.getAssignedTechnicianId() != null ? userName(wo.getAssignedTechnicianId()) : null)
                .createdBy(wo.getCreatedBy())
                .createdByName(wo.getCreatedBy() != null ? userName(wo.getCreatedBy()) : "System")
                .scheduledDate(wo.getScheduledDate())
                .expectedEndTime(wo.getExpectedEndTime())
                .downtimeStart(wo.getDowntimeStart())
                .downtimeEnd(wo.getDowntimeEnd())
                .downtimeMinutes(wo.getDowntimeMinutes())
                .resolutionNotes(wo.getResolutionNotes())
                .cost(wo.getCost())
                .cancellationReason(wo.getCancellationReason())
                .overdue(isOverdue(wo, LocalDate.now()))
                .createdAt(wo.getCreatedAt())
                .updatedAt(wo.getUpdatedAt())
                .serviceLogs(logs)
                .build();
    }

    private boolean isOverdue(WorkOrder wo, LocalDate today) {
        if (wo.getScheduledDate() == null) return false;
        if ("COMPLETED".equalsIgnoreCase(wo.getStatus()) || "CANCELLED".equalsIgnoreCase(wo.getStatus())) return false;
        return wo.getScheduledDate().isBefore(today);
    }

    @Transactional(readOnly = true)
    public MyTasksResponseDto getMyTasks(Long technicianId, String status, String type, String priority, int page, int size) {
        List<WorkOrder> allAssigned = workOrderRepository.findByAssignedTechnicianIdOrderByCreatedAtDesc(technicianId);
        LocalDate today = LocalDate.now();
        LocalDate weekEnd = today.plusDays(7);

        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (String s : List.of("OPEN", "ASSIGNED", "IN_PROGRESS", "COMPLETED", "CANCELLED")) {
            statusCounts.put(s, 0L);
        }
        long overdueCount = 0;
        for (WorkOrder wo : allAssigned) {
            statusCounts.merge(wo.getStatus(), 1L, Long::sum);
            if (isOverdue(wo, today)) {
                overdueCount++;
            }
        }

        List<WorkOrder> filtered = allAssigned.stream()
                .filter(w -> status == null || status.isBlank() || status.equalsIgnoreCase(w.getStatus()))
                .filter(w -> type == null || type.isBlank() || type.equalsIgnoreCase(w.getType()))
                .filter(w -> priority == null || priority.isBlank() || priority.equalsIgnoreCase(w.getPriority()))
                .sorted(Comparator
                        .comparingInt((WorkOrder w) -> priorityRank(w.getPriority()))
                        .thenComparing(WorkOrder::getScheduledDate, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, size);
        int fromIdx = safePage * safeSize;
        List<WorkOrder> pageItems = fromIdx >= filtered.size()
                ? Collections.emptyList()
                : filtered.subList(fromIdx, Math.min(fromIdx + safeSize, filtered.size()));

        List<WorkOrderDto> overdue = new ArrayList<>();
        List<WorkOrderDto> todayList = new ArrayList<>();
        List<WorkOrderDto> thisWeek = new ArrayList<>();
        List<WorkOrderDto> later = new ArrayList<>();

        for (WorkOrder w : pageItems) {
            WorkOrderDto dto = toDto(w, false);
            if (Boolean.TRUE.equals(dto.getOverdue())) {
                overdue.add(dto);
            } else if (w.getScheduledDate() != null && w.getScheduledDate().isEqual(today)) {
                todayList.add(dto);
            } else if (w.getScheduledDate() != null && !w.getScheduledDate().isAfter(weekEnd)) {
                thisWeek.add(dto);
            } else {
                later.add(dto);
            }
        }

        return MyTasksResponseDto.builder()
                .statusCounts(statusCounts)
                .overdueCount(overdueCount)
                .totalElements(filtered.size())
                .page(safePage)
                .size(safeSize)
                .overdue(overdue)
                .today(todayList)
                .thisWeek(thisWeek)
                .later(later)
                .build();
    }

    private int priorityRank(String priority) {
        if (priority == null) return 99;
        return switch (priority.toUpperCase()) {
            case "CRITICAL" -> 0;
            case "HIGH" -> 1;
            case "MEDIUM" -> 2;
            case "LOW" -> 3;
            default -> 4;
        };
    }

    @Transactional(readOnly = true)
    public List<TechnicianWorkloadDto> getTechnicianWorkloads(Long institutionId) {
        LocalDate today = LocalDate.now();
        Map<Long, Object[]> workloadMap = new HashMap<>();
        for (Object[] row : workOrderRepository.findTechnicianWorkloadsByInstitution(institutionId, today)) {
            Long techId = ((Number) row[0]).longValue();
            workloadMap.put(techId, row);
        }

        List<User> institutionUsers = userRepository.findByInstitutionIdAndMembershipStatus(institutionId, "APPROVED");
        List<TechnicianWorkloadDto> result = new ArrayList<>();
        for (User u : institutionUsers) {
            boolean isTech = userRoleRepository.findByUserId(u.getId()).stream()
                    .map(ur -> roleRepository.findById(ur.getRoleId()))
                    .flatMap(Optional::stream)
                    .map(Role::getName)
                    .anyMatch("LAB_TECHNICIAN"::equalsIgnoreCase);
            if (!isTech) continue;

            Object[] stats = workloadMap.get(u.getId());
            long active = stats != null && stats[1] != null ? ((Number) stats[1]).longValue() : 0L;
            long inProgress = stats != null && stats[2] != null ? ((Number) stats[2]).longValue() : 0L;
            long overdue = stats != null && stats[3] != null ? ((Number) stats[3]).longValue() : 0L;
            LocalDate nextSched = stats != null ? (LocalDate) stats[4] : null;

            result.add(TechnicianWorkloadDto.builder()
                    .technicianId(u.getId())
                    .fullName((u.getFullName() != null && !u.getFullName().isBlank()) ? u.getFullName() : u.getEmail())
                    .email(u.getEmail())
                    .activeTaskCount(active)
                    .inProgressTaskCount(inProgress)
                    .overdueTaskCount(overdue)
                    .nextScheduledDate(nextSched)
                    .build());
        }
        result.sort(Comparator.comparingLong(TechnicianWorkloadDto::getActiveTaskCount)
                .thenComparing(TechnicianWorkloadDto::getFullName, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private String userName(Long userId) {
        if (userId == null) return null;
        return userRepository.findById(userId)
                .map(u -> (u.getFullName() != null && !u.getFullName().isBlank()) ? u.getFullName() : u.getEmail())
                .orElse("User #" + userId);
    }
}

