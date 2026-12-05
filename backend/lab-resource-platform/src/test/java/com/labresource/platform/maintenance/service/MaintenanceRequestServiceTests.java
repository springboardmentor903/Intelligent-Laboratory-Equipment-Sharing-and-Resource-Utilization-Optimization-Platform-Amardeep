package com.labresource.platform.maintenance.service;

import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.maintenance.dto.MaintenanceRequestDto;
import com.labresource.platform.maintenance.entity.MaintenanceRequest;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.repository.MaintenanceRequestRepository;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MaintenanceRequestServiceTests {

    @Mock private MaintenanceRequestRepository requestRepository;
    @Mock private EquipmentRepository equipmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private WorkOrderService workOrderService;

    private MaintenanceRequestService service;

    @BeforeEach
    void setUp() {
        service = new MaintenanceRequestService(
                requestRepository, equipmentRepository, userRepository, workOrderService);
    }

    @Test
    void submitRequestCreatesPendingRequest() {
        Equipment eq = new Equipment();
        eq.setId(10L);
        eq.setInstitutionId(1L);
        eq.setName("Spectrometer");
        eq.setAssetTag("EQ-010");

        when(equipmentRepository.findById(10L)).thenReturn(Optional.of(eq));
        when(requestRepository.save(any(MaintenanceRequest.class))).thenAnswer(inv -> {
            MaintenanceRequest r = inv.getArgument(0);
            r.setId(100L);
            return r;
        });

        User u = new User();
        u.setId(5L);
        u.setFullName("Alex Lee");
        when(userRepository.findById(5L)).thenReturn(Optional.of(u));

        MaintenanceRequestDto dto = service.submitRequest(10L, 5L, "Laser alignment", "Beam drifted", "high");

        assertEquals(100L, dto.getId());
        assertEquals("PENDING", dto.getStatus());
        assertEquals("HIGH", dto.getPriority());
        assertEquals(1L, dto.getInstitutionId());
        assertEquals("Spectrometer", dto.getEquipmentName());
    }

    @Test
    void submitRequestRejectsInvalidPriority() {
        assertThrows(IllegalArgumentException.class,
                () -> service.submitRequest(10L, 5L, "Title", "Desc", "URGENT"));
        verify(requestRepository, never()).save(any());
    }

    @Test
    void approveRequestCreatesWorkOrder() {
        MaintenanceRequest req = new MaintenanceRequest();
        req.setId(50L);
        req.setEquipmentId(10L);
        req.setInstitutionId(1L);
        req.setRequestedBy(5L);
        req.setTitle("Pump leak");
        req.setDescription("Oil dripping");
        req.setPriority("HIGH");
        req.setStatus("PENDING");

        WorkOrder wo = new WorkOrder();
        wo.setId(77L);
        wo.setWorkOrderNumber("WO-2026-000001");

        when(requestRepository.findById(50L)).thenReturn(Optional.of(req));
        when(workOrderService.createWorkOrder(
                eq(10L), eq(1L), eq("CORRECTIVE"), eq("HIGH"),
                eq("Pump leak"), eq("Oil dripping"), eq(50L), isNull(), eq(9L), isNull()))
                .thenReturn(wo);
        when(requestRepository.save(any(MaintenanceRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(equipmentRepository.findById(10L)).thenReturn(Optional.empty());
        when(userRepository.findById(anyLong())).thenReturn(Optional.empty());

        MaintenanceRequestDto dto = service.approveRequest(50L, 9L, 1L, "Approved for repair");

        assertEquals("APPROVED", dto.getStatus());
        assertEquals(77L, dto.getWorkOrderId());
        assertEquals("Approved for repair", dto.getReviewRemarks());
    }

    @Test
    void approveRequestRejectsCrossInstitutionManager() {
        MaintenanceRequest req = new MaintenanceRequest();
        req.setId(50L);
        req.setInstitutionId(1L);
        req.setStatus("PENDING");

        when(requestRepository.findById(50L)).thenReturn(Optional.of(req));

        assertThrows(SecurityException.class,
                () -> service.approveRequest(50L, 9L, 2L, "ok"));
        verify(workOrderService, never()).createWorkOrder(any(), any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectRequestRequiresRemarks() {
        assertThrows(IllegalArgumentException.class,
                () -> service.rejectRequest(50L, 9L, 1L, "   "));
    }
}
