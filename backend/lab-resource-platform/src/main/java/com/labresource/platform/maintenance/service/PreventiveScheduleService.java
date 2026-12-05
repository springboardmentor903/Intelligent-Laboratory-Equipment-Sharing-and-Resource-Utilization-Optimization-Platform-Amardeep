package com.labresource.platform.maintenance.service;

import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.maintenance.dto.PreventiveScheduleDto;
import com.labresource.platform.maintenance.entity.PreventiveSchedule;
import com.labresource.platform.maintenance.repository.PreventiveScheduleRepository;
import com.labresource.platform.maintenance.repository.WorkOrderRepository;
import com.labresource.platform.notification.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
public class PreventiveScheduleService {

    private static final List<String> ACTIVE_WO_STATUSES = List.of("OPEN", "ASSIGNED", "IN_PROGRESS");

    private final PreventiveScheduleRepository scheduleRepository;
    private final EquipmentRepository equipmentRepository;
    private final WorkOrderRepository workOrderRepository;
    private final WorkOrderService workOrderService;

    @Autowired(required = false)
    private NotificationService notificationService;

    public PreventiveScheduleService(
            PreventiveScheduleRepository scheduleRepository,
            EquipmentRepository equipmentRepository,
            WorkOrderRepository workOrderRepository,
            WorkOrderService workOrderService) {
        this.scheduleRepository = scheduleRepository;
        this.equipmentRepository = equipmentRepository;
        this.workOrderRepository = workOrderRepository;
        this.workOrderService = workOrderService;
    }

    @Transactional
    public PreventiveScheduleDto createSchedule(
            Long equipmentId, String title, String description,
            Integer repeatPeriodDays, LocalDate nextDueDate, Long actorId, Long actorInstitutionId) {
        if (equipmentId == null) throw new IllegalArgumentException("Equipment ID is required");
        if (title == null || title.isBlank()) throw new IllegalArgumentException("Title is required");
        if (repeatPeriodDays == null || repeatPeriodDays < 1) {
            throw new IllegalArgumentException("Repeat period (days) must be at least 1");
        }

        Equipment eq = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + equipmentId));
        if (!Objects.equals(eq.getInstitutionId(), actorInstitutionId)) {
            throw new SecurityException("Cannot create schedule for equipment in another institution");
        }

        PreventiveSchedule schedule = new PreventiveSchedule();
        schedule.setEquipmentId(equipmentId);
        schedule.setInstitutionId(eq.getInstitutionId());
        schedule.setTitle(title.trim());
        schedule.setDescription(description != null ? description.trim() : null);
        schedule.setRepeatPeriodDays(repeatPeriodDays);
        schedule.setNextDueDate(nextDueDate != null ? nextDueDate : LocalDate.now().plusDays(repeatPeriodDays));
        schedule.setActive(true);
        schedule.setCreatedBy(actorId);
        schedule.setCreatedAt(LocalDateTime.now());
        schedule.setUpdatedAt(LocalDateTime.now());

        return toDto(scheduleRepository.save(schedule));
    }

    @Transactional
    public PreventiveScheduleDto updateSchedule(
            Long scheduleId, String title, String description,
            Integer repeatPeriodDays, LocalDate nextDueDate, Long actorInstitutionId) {
        PreventiveSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new IllegalArgumentException("Preventive schedule not found: " + scheduleId));
        if (!Objects.equals(schedule.getInstitutionId(), actorInstitutionId)) {
            throw new SecurityException("Cannot update schedule for another institution");
        }

        if (title != null && !title.isBlank()) schedule.setTitle(title.trim());
        if (description != null) schedule.setDescription(description.trim());
        if (repeatPeriodDays != null && repeatPeriodDays >= 1) schedule.setRepeatPeriodDays(repeatPeriodDays);
        if (nextDueDate != null) schedule.setNextDueDate(nextDueDate);
        schedule.setUpdatedAt(LocalDateTime.now());

        return toDto(scheduleRepository.save(schedule));
    }

    @Transactional
    public PreventiveScheduleDto setActive(Long scheduleId, boolean active, Long actorInstitutionId) {
        PreventiveSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new IllegalArgumentException("Preventive schedule not found: " + scheduleId));
        if (!Objects.equals(schedule.getInstitutionId(), actorInstitutionId)) {
            throw new SecurityException("Cannot modify schedule for another institution");
        }
        schedule.setActive(active);
        schedule.setUpdatedAt(LocalDateTime.now());
        return toDto(scheduleRepository.save(schedule));
    }

    @Transactional(readOnly = true)
    public List<PreventiveScheduleDto> listSchedules(Long institutionId, Long equipmentId) {
        List<PreventiveSchedule> list = equipmentId != null
                ? scheduleRepository.findByEquipmentIdOrderByNextDueDateAsc(equipmentId)
                : scheduleRepository.findByInstitutionIdOrderByNextDueDateAsc(institutionId);
        return list.stream()
                .filter(s -> institutionId == null || institutionId.equals(s.getInstitutionId()))
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public int generateDuePreventiveWorkOrders() {
        LocalDate threshold = LocalDate.now().plusDays(7);
        List<PreventiveSchedule> dueSchedules = scheduleRepository.findByActiveTrueAndNextDueDateLessThanEqual(threshold);
        int created = 0;
        for (PreventiveSchedule schedule : dueSchedules) {
            boolean hasActiveWo = workOrderRepository.existsByScheduleIdAndStatusIn(schedule.getId(), ACTIVE_WO_STATUSES);
            if (hasActiveWo) continue;

            var wo = workOrderService.createWorkOrder(
                    schedule.getEquipmentId(),
                    schedule.getInstitutionId(),
                    "PREVENTIVE",
                    "MEDIUM",
                    schedule.getTitle(),
                    schedule.getDescription() != null ? schedule.getDescription() : "Scheduled preventive maintenance",
                    null,
                    schedule.getId(),
                    schedule.getCreatedBy(),
                    schedule.getNextDueDate()
            );
            if (notificationService != null && wo != null) {
                notificationService.notifyInstitutionRole(
                        schedule.getInstitutionId(),
                        "LAB_MANAGER",
                        "PREVENTIVE_WO_CREATED",
                        "Preventive Work Order Created: " + wo.getWorkOrderNumber(),
                        "Preventive maintenance due on " + schedule.getNextDueDate() + ": " + schedule.getTitle(),
                        "WORK_ORDER",
                        wo.getId(),
                        false
                );
            }
            created++;
        }
        return created;
    }

    public String computeScheduleStatus(LocalDate nextDueDate) {
        if (nextDueDate == null) return "OK";
        LocalDate today = LocalDate.now();
        if (nextDueDate.isBefore(today)) return "OVERDUE";
        if (!nextDueDate.isAfter(today.plusDays(7))) return "DUE_SOON";
        return "OK";
    }

    private PreventiveScheduleDto toDto(PreventiveSchedule s) {
        Equipment eq = equipmentRepository.findById(s.getEquipmentId()).orElse(null);
        return PreventiveScheduleDto.builder()
                .id(s.getId())
                .equipmentId(s.getEquipmentId())
                .equipmentName(eq != null ? eq.getName() : "Equipment #" + s.getEquipmentId())
                .assetTag(eq != null ? eq.getAssetTag() : null)
                .institutionId(s.getInstitutionId())
                .title(s.getTitle())
                .description(s.getDescription())
                .repeatPeriodDays(s.getRepeatPeriodDays())
                .lastCompletedDate(s.getLastCompletedDate())
                .nextDueDate(s.getNextDueDate())
                .active(s.getActive())
                .scheduleStatus(computeScheduleStatus(s.getNextDueDate()))
                .createdBy(s.getCreatedBy())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .build();
    }
}

