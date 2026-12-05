package com.labresource.platform.calibration.service;

import com.labresource.platform.calibration.dto.CalibrationOverviewDto;
import com.labresource.platform.calibration.entity.CalibrationRecord;
import com.labresource.platform.calibration.repository.CalibrationRecordRepository;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.institution.entity.Department;
import com.labresource.platform.institution.repository.DepartmentRepository;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.repository.WorkOrderRepository;
import com.labresource.platform.maintenance.service.WorkOrderService;
import com.labresource.platform.notification.service.NotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class CalibrationTrackingService {

    private static final List<String> ACTIVE_WO_STATUSES = List.of("OPEN", "ASSIGNED", "IN_PROGRESS");
    private static final int DUE_SOON_THRESHOLD_DAYS = 14;

    private final EquipmentRepository equipmentRepository;
    private final CalibrationRecordRepository calibrationRepository;
    private final DepartmentRepository departmentRepository;
    private final WorkOrderRepository workOrderRepository;
    private final WorkOrderService workOrderService;

    @Autowired(required = false)
    private NotificationService notificationService;

    public CalibrationTrackingService(
            EquipmentRepository equipmentRepository,
            CalibrationRecordRepository calibrationRepository,
            DepartmentRepository departmentRepository,
            WorkOrderRepository workOrderRepository,
            WorkOrderService workOrderService) {
        this.equipmentRepository = equipmentRepository;
        this.calibrationRepository = calibrationRepository;
        this.departmentRepository = departmentRepository;
        this.workOrderRepository = workOrderRepository;
        this.workOrderService = workOrderService;
    }

    public String calculateCalibrationState(LocalDate nextDueDate, LocalDate today) {
        if (nextDueDate == null) return "NONE";
        if (nextDueDate.isBefore(today)) return "EXPIRED";
        if (!nextDueDate.isAfter(today.plusDays(DUE_SOON_THRESHOLD_DAYS))) return "DUE_SOON";
        return "VALID";
    }

    @Transactional(readOnly = true)
    public CalibrationOverviewDto.PageResponse getOverview(
            Long institutionId,
            Long departmentId,
            String state,
            String keyword,
            String sortBy,
            String sortDir,
            int page,
            int size) {
        List<CalibrationOverviewDto> rows = buildOverviewRows(institutionId);

        String kw = keyword != null ? keyword.trim().toLowerCase(Locale.ROOT) : "";
        List<CalibrationOverviewDto> filtered = rows.stream()
                .filter(r -> departmentId == null || Objects.equals(departmentId, r.getDepartmentId()))
                .filter(r -> state == null || state.isBlank() || state.equalsIgnoreCase(r.getCalibrationState()))
                .filter(r -> kw.isEmpty()
                        || (r.getEquipmentName() != null && r.getEquipmentName().toLowerCase(Locale.ROOT).contains(kw))
                        || (r.getAssetTag() != null && r.getAssetTag().toLowerCase(Locale.ROOT).contains(kw)))
                .toList();

        List<CalibrationOverviewDto> mutable = new ArrayList<>(filtered);
        Comparator<CalibrationOverviewDto> comp = switch (sortBy != null ? sortBy : "daysUntilDue") {
            case "equipmentName" -> Comparator.comparing(CalibrationOverviewDto::getEquipmentName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "latestCalibrationDate" -> Comparator.comparing(CalibrationOverviewDto::getLatestCalibrationDate, Comparator.nullsLast(Comparator.naturalOrder()));
            case "nextDueDate" -> Comparator.comparing(CalibrationOverviewDto::getNextDueDate, Comparator.nullsLast(Comparator.naturalOrder()));
            case "calibrationState" -> Comparator.comparing(CalibrationOverviewDto::getCalibrationState, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparing(CalibrationOverviewDto::getDaysUntilDue, Comparator.nullsLast(Comparator.naturalOrder()));
        };
        if ("desc".equalsIgnoreCase(sortDir)) {
            comp = comp.reversed();
        }
        mutable.sort(comp);

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, size);
        int totalElements = mutable.size();
        int totalPages = totalElements == 0 ? 1 : (int) Math.ceil((double) totalElements / safeSize);
        int fromIdx = safePage * safeSize;
        List<CalibrationOverviewDto> content = fromIdx >= totalElements
                ? Collections.emptyList()
                : mutable.subList(fromIdx, Math.min(fromIdx + safeSize, totalElements));

        return CalibrationOverviewDto.PageResponse.builder()
                .content(content)
                .page(safePage)
                .size(safeSize)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .build();
    }

    @Transactional(readOnly = true)
    public List<CalibrationOverviewDto> getReminders(Long institutionId) {
        return buildOverviewRows(institutionId).stream()
                .filter(r -> "EXPIRED".equals(r.getCalibrationState()) || "DUE_SOON".equals(r.getCalibrationState()))
                .sorted(Comparator.comparing(CalibrationOverviewDto::getDaysUntilDue, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Transactional
    public WorkOrder createCalibrationWorkOrder(Long equipmentId, Long actorId, Long institutionId) {
        Equipment eq = equipmentRepository.findById(equipmentId)
                .orElseThrow(() -> new IllegalArgumentException("Equipment not found: " + equipmentId));
        if (!Objects.equals(eq.getInstitutionId(), institutionId)) {
            throw new SecurityException("Cannot create calibration work order for another institution's equipment");
        }
        if (workOrderRepository.existsByEquipmentIdAndTypeAndStatusIn(equipmentId, "CALIBRATION", ACTIVE_WO_STATUSES)) {
            throw new IllegalStateException("An active calibration work order already exists for this equipment");
        }

        LocalDate today = LocalDate.now();
        List<CalibrationRecord> records = calibrationRepository.findByEquipment_IdOrderByCalibrationDateDesc(equipmentId);
        String state = records.isEmpty() ? "NONE" : calculateCalibrationState(records.get(0).getNextDueDate(), today);
        String priority = "EXPIRED".equals(state) ? "HIGH" : "MEDIUM";
        String title = "Calibration: " + eq.getName();
        String description = "Calibration work order for " + eq.getName()
                + (eq.getAssetTag() != null ? " (" + eq.getAssetTag() + ")" : "")
                + ". Current calibration state: " + state;

        return workOrderService.createWorkOrder(
                equipmentId,
                institutionId,
                "CALIBRATION",
                priority,
                title,
                description,
                null,
                null,
                actorId,
                today
        );
    }

    @Transactional
    public int generateDueCalibrationWorkOrders() {
        LocalDate today = LocalDate.now();
        List<Equipment> allEquipment = equipmentRepository.findAll();
        int created = 0;

        for (Equipment eq : allEquipment) {
            if ("RETIRED".equalsIgnoreCase(eq.getStatus())) continue;
            List<CalibrationRecord> records = calibrationRepository.findByEquipment_IdOrderByCalibrationDateDesc(eq.getId());
            if (records.isEmpty()) continue;

            LocalDate nextDue = records.get(0).getNextDueDate();
            String state = calculateCalibrationState(nextDue, today);
            if (!"DUE_SOON".equals(state) && !"EXPIRED".equals(state)) continue;

            if (workOrderRepository.existsByEquipmentIdAndTypeAndStatusIn(eq.getId(), "CALIBRATION", ACTIVE_WO_STATUSES)) {
                continue;
            }

            String priority = "EXPIRED".equals(state) ? "HIGH" : "MEDIUM";
            WorkOrder wo = workOrderService.createWorkOrder(
                    eq.getId(),
                    eq.getInstitutionId(),
                    "CALIBRATION",
                    priority,
                    "Scheduled Calibration: " + eq.getName(),
                    "Auto-generated calibration work order (state: " + state + ", due: " + nextDue + ").",
                    null,
                    null,
                    null,
                    nextDue.isBefore(today) ? today : nextDue
            );
            if (notificationService != null && wo != null) {
                notificationService.notifyInstitutionRole(
                        eq.getInstitutionId(),
                        "LAB_MANAGER",
                        "CALIBRATION_WO_CREATED",
                        "Calibration Work Order Created: " + wo.getWorkOrderNumber(),
                        "Calibration work order generated for " + eq.getName() + " (state: " + state + ").",
                        "WORK_ORDER",
                        wo.getId(),
                        "EXPIRED".equals(state)
                );
            }
            created++;
        }
        return created;
    }

    private List<CalibrationOverviewDto> buildOverviewRows(Long institutionId) {
        LocalDate today = LocalDate.now();
        List<Equipment> equipmentList = equipmentRepository.findAll().stream()
                .filter(e -> institutionId == null || Objects.equals(institutionId, e.getInstitutionId()))
                .filter(e -> !"RETIRED".equalsIgnoreCase(e.getStatus()))
                .toList();

        Map<Long, String> deptNames = new HashMap<>();
        for (Department d : departmentRepository.findAll()) {
            deptNames.put(d.getId(), d.getName());
        }

        Map<Long, WorkOrder> activeCalibrationWos = new HashMap<>();
        if (institutionId != null) {
            for (WorkOrder wo : workOrderRepository.findByInstitutionIdAndTypeAndStatusIn(institutionId, "CALIBRATION", ACTIVE_WO_STATUSES)) {
                activeCalibrationWos.putIfAbsent(wo.getEquipmentId(), wo);
            }
        }

        List<CalibrationOverviewDto> result = new ArrayList<>();
        for (Equipment eq : equipmentList) {
            List<CalibrationRecord> recs = calibrationRepository.findByEquipment_IdOrderByCalibrationDateDesc(eq.getId());
            CalibrationRecord latest = recs.isEmpty() ? null : recs.get(0);
            LocalDate latestDate = latest != null ? latest.getCalibrationDate() : null;
            LocalDate nextDue = latest != null ? latest.getNextDueDate() : null;
            Long daysUntilDue = nextDue != null ? ChronoUnit.DAYS.between(today, nextDue) : null;
            String state = calculateCalibrationState(nextDue, today);
            WorkOrder activeWo = activeCalibrationWos.get(eq.getId());

            result.add(CalibrationOverviewDto.builder()
                    .equipmentId(eq.getId())
                    .equipmentName(eq.getName())
                    .assetTag(eq.getAssetTag())
                    .institutionId(eq.getInstitutionId())
                    .departmentId(eq.getDepartmentId())
                    .departmentName(eq.getDepartmentId() != null ? deptNames.getOrDefault(eq.getDepartmentId(), "Department #" + eq.getDepartmentId()) : "General")
                    .latestCalibrationId(latest != null ? latest.getId() : null)
                    .latestCalibrationDate(latestDate)
                    .nextDueDate(nextDue)
                    .daysUntilDue(daysUntilDue)
                    .calibrationState(state)
                    .latestResult(latest != null ? latest.getResult() : null)
                    .activeCalibrationWorkOrderId(activeWo != null ? activeWo.getId() : null)
                    .activeCalibrationWorkOrderNumber(activeWo != null ? activeWo.getWorkOrderNumber() : null)
                    .build());
        }
        return result;
    }
}
