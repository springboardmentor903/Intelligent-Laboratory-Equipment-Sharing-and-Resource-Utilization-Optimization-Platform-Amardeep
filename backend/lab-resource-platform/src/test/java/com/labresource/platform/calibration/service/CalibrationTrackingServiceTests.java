package com.labresource.platform.calibration.service;

import com.labresource.platform.calibration.dto.CalibrationOverviewDto;
import com.labresource.platform.calibration.entity.CalibrationRecord;
import com.labresource.platform.calibration.repository.CalibrationRecordRepository;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.institution.repository.DepartmentRepository;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.repository.WorkOrderRepository;
import com.labresource.platform.maintenance.service.WorkOrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CalibrationTrackingServiceTests {

    @Mock private EquipmentRepository equipmentRepository;
    @Mock private CalibrationRecordRepository calibrationRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private WorkOrderRepository workOrderRepository;
    @Mock private WorkOrderService workOrderService;

    private CalibrationTrackingService service;

    @BeforeEach
    void setUp() {
        service = new CalibrationTrackingService(
                equipmentRepository, calibrationRepository, departmentRepository, workOrderRepository, workOrderService);
    }

    @Test
    void calculatesCalibrationStatesCorrectly() {
        LocalDate today = LocalDate.now();
        assertEquals("NONE", service.calculateCalibrationState(null, today));
        assertEquals("EXPIRED", service.calculateCalibrationState(today.minusDays(1), today));
        assertEquals("DUE_SOON", service.calculateCalibrationState(today.plusDays(7), today));
        assertEquals("VALID", service.calculateCalibrationState(today.plusDays(30), today));
    }

    @Test
    void remindersSortedByUrgencyAndExcludeValidOrNone() {
        Equipment eqExpired = new Equipment();
        eqExpired.setId(1L);
        eqExpired.setInstitutionId(1L);
        eqExpired.setName("Expired Scope");
        eqExpired.setStatus("AVAILABLE");

        Equipment eqSoon = new Equipment();
        eqSoon.setId(2L);
        eqSoon.setInstitutionId(1L);
        eqSoon.setName("Soon Balance");
        eqSoon.setStatus("AVAILABLE");

        Equipment eqValid = new Equipment();
        eqValid.setId(3L);
        eqValid.setInstitutionId(1L);
        eqValid.setName("Valid Laser");
        eqValid.setStatus("AVAILABLE");

        CalibrationRecord recExp = new CalibrationRecord();
        recExp.setId(11L);
        recExp.setCalibrationDate(LocalDate.now().minusMonths(6));
        recExp.setNextDueDate(LocalDate.now().minusDays(5));
        recExp.setResult("PASS");

        CalibrationRecord recSoon = new CalibrationRecord();
        recSoon.setId(12L);
        recSoon.setCalibrationDate(LocalDate.now().minusMonths(6));
        recSoon.setNextDueDate(LocalDate.now().plusDays(5));
        recSoon.setResult("PASS");

        CalibrationRecord recValid = new CalibrationRecord();
        recValid.setId(13L);
        recValid.setCalibrationDate(LocalDate.now().minusDays(10));
        recValid.setNextDueDate(LocalDate.now().plusDays(90));
        recValid.setResult("PASS");

        when(equipmentRepository.findAll()).thenReturn(List.of(eqSoon, eqValid, eqExpired));
        when(departmentRepository.findAll()).thenReturn(List.of());
        when(workOrderRepository.findByInstitutionIdAndTypeAndStatusIn(eq(1L), eq("CALIBRATION"), anyList())).thenReturn(List.of());
        when(calibrationRepository.findByEquipment_IdOrderByCalibrationDateDesc(1L)).thenReturn(List.of(recExp));
        when(calibrationRepository.findByEquipment_IdOrderByCalibrationDateDesc(2L)).thenReturn(List.of(recSoon));
        when(calibrationRepository.findByEquipment_IdOrderByCalibrationDateDesc(3L)).thenReturn(List.of(recValid));

        List<CalibrationOverviewDto> reminders = service.getReminders(1L);

        assertEquals(2, reminders.size());
        assertEquals("EXPIRED", reminders.get(0).getCalibrationState());
        assertEquals("DUE_SOON", reminders.get(1).getCalibrationState());
    }

    @Test
    void generateDueCalibrationWorkOrdersSkipsIfActiveExists() {
        Equipment eq = new Equipment();
        eq.setId(1L);
        eq.setInstitutionId(1L);
        eq.setName("Spectrometer");
        eq.setStatus("AVAILABLE");

        CalibrationRecord rec = new CalibrationRecord();
        rec.setNextDueDate(LocalDate.now().minusDays(2));

        when(equipmentRepository.findAll()).thenReturn(List.of(eq));
        when(calibrationRepository.findByEquipment_IdOrderByCalibrationDateDesc(1L)).thenReturn(List.of(rec));
        when(workOrderRepository.existsByEquipmentIdAndTypeAndStatusIn(eq(1L), eq("CALIBRATION"), anyList()))
                .thenReturn(true);

        int created = service.generateDueCalibrationWorkOrders();

        assertEquals(0, created);
        verify(workOrderService, never()).createWorkOrder(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }
}
