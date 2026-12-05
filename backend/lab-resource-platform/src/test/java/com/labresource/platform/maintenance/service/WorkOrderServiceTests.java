package com.labresource.platform.maintenance.service;

import com.labresource.platform.booking.entity.Booking;
import com.labresource.platform.booking.repository.BookingAuditLogRepository;
import com.labresource.platform.booking.repository.BookingRepository;
import com.labresource.platform.booking.waitlist.entity.WaitlistEntry;
import com.labresource.platform.booking.waitlist.repository.WaitlistRepository;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.maintenance.dto.WorkOrderDto;
import com.labresource.platform.maintenance.entity.WorkOrder;
import com.labresource.platform.maintenance.repository.PreventiveScheduleRepository;
import com.labresource.platform.maintenance.repository.WorkOrderRepository;
import com.labresource.platform.maintenance.repository.WorkOrderServiceLogRepository;
import com.labresource.platform.user.entity.Role;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.entity.UserRole;
import com.labresource.platform.user.repository.RoleRepository;
import com.labresource.platform.user.repository.UserRepository;
import com.labresource.platform.user.repository.UserRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkOrderServiceTests {

    @Mock private WorkOrderRepository workOrderRepository;
    @Mock private WorkOrderServiceLogRepository serviceLogRepository;
    @Mock private EquipmentRepository equipmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserRoleRepository userRoleRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private BookingAuditLogRepository bookingAuditLogRepository;
    @Mock private WaitlistRepository waitlistRepository;
    @Mock private PreventiveScheduleRepository scheduleRepository;
    @Mock private ApplicationEventPublisher eventPublisher;

    private WorkOrderService service;

    @BeforeEach
    void setUp() {
        service = new WorkOrderService(
                workOrderRepository, serviceLogRepository, equipmentRepository,
                userRepository, userRoleRepository, roleRepository,
                bookingRepository, bookingAuditLogRepository, waitlistRepository,
                scheduleRepository, eventPublisher);
    }

    @Test
    void createWorkOrderFormatsNumberProperly() {
        int year = LocalDate.now().getYear();
        when(workOrderRepository.countByWorkOrderNumberStartingWith("WO-" + year + "-")).thenReturn(0L);
        when(workOrderRepository.save(any(WorkOrder.class))).thenAnswer(inv -> {
            WorkOrder w = inv.getArgument(0);
            w.setId(1L);
            return w;
        });

        WorkOrder wo = service.createWorkOrder(10L, 1L, "CORRECTIVE", "HIGH", "Fix laser", "Details", null, null, 2L, null);

        assertEquals("WO-" + year + "-000001", wo.getWorkOrderNumber());
        assertEquals("OPEN", wo.getStatus());
        verify(serviceLogRepository).save(any());
    }

    @Test
    void assignTechnicianValidatesRoleAndInstitution() {
        WorkOrder wo = new WorkOrder();
        wo.setId(1L);
        wo.setInstitutionId(1L);
        wo.setStatus("OPEN");
        wo.setEquipmentId(10L);

        User tech = new User();
        tech.setId(20L);
        tech.setInstitutionId(1L);
        tech.setFullName("Sam Tech");

        Role techRole = new Role("LAB_TECHNICIAN", "Lab Tech");
        techRole.setId((short) 3);

        when(workOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(wo));
        when(userRepository.findById(20L)).thenReturn(Optional.of(tech));
        when(userRoleRepository.findByUserId(20L)).thenReturn(List.of(new UserRole(20L, (short) 3)));
        when(roleRepository.findById((short) 3)).thenReturn(Optional.of(techRole));
        when(workOrderRepository.save(any(WorkOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(equipmentRepository.findById(10L)).thenReturn(Optional.empty());
        when(serviceLogRepository.findByWorkOrderIdOrderByCreatedAtAsc(1L)).thenReturn(List.of());

        WorkOrderDto dto = service.assignTechnician(1L, 20L, 9L, 1L);

        assertEquals("ASSIGNED", dto.getStatus());
        assertEquals(20L, dto.getAssignedTechnicianId());
    }

    @Test
    void startWorkOrderSetsUnderMaintenanceAndCancelsOverlappingBookings() {
        WorkOrder wo = new WorkOrder();
        wo.setId(1L);
        wo.setInstitutionId(1L);
        wo.setEquipmentId(10L);
        wo.setAssignedTechnicianId(20L);
        wo.setStatus("ASSIGNED");

        Equipment eq = new Equipment();
        eq.setId(10L);
        eq.setInstitutionId(1L);
        eq.setStatus("AVAILABLE");

        Booking booking = new Booking();
        booking.setId(200L);
        booking.setEquipmentId(10L);
        booking.setUserId(30L);
        booking.setStatus("CONFIRMED");

        WaitlistEntry wl = new WaitlistEntry();
        wl.setId(300L);
        wl.setEquipmentId(10L);
        wl.setStatus("OFFERED");
        wl.setRequestedStartTime(LocalDateTime.now().plusMinutes(10));
        wl.setRequestedEndTime(LocalDateTime.now().plusHours(2));

        when(workOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(wo));
        when(equipmentRepository.findById(10L)).thenReturn(Optional.of(eq));
        when(bookingRepository.findByEquipmentIdAndStatusInAndStartTimeLessThanAndEndTimeGreaterThan(
                eq(10L), anyList(), any(), any())).thenReturn(List.of(booking));
        when(waitlistRepository.findByEquipmentIdAndStatusOrderByCreatedAtAsc(10L, "OFFERED"))
                .thenReturn(List.of(wl));
        when(workOrderRepository.save(any(WorkOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(serviceLogRepository.findByWorkOrderIdOrderByCreatedAtAsc(1L)).thenReturn(List.of());

        WorkOrderDto dto = service.startWorkOrder(1L, LocalDateTime.now().plusHours(3), 20L, false);

        assertEquals("IN_PROGRESS", dto.getStatus());
        assertEquals("UNDER_MAINTENANCE", eq.getStatus());
        assertEquals("CANCELLED", booking.getStatus());
        assertEquals("Equipment under maintenance", booking.getCancellationReason());
        assertEquals("EXPIRED", wl.getStatus());
        verify(equipmentRepository).save(eq);
        verify(bookingRepository).save(booking);
        verify(waitlistRepository).save(wl);
    }

    @Test
    void completeWorkOrderRestoresEquipmentWhenNoOtherInProgressExists() {
        WorkOrder wo = new WorkOrder();
        wo.setId(1L);
        wo.setInstitutionId(1L);
        wo.setEquipmentId(10L);
        wo.setAssignedTechnicianId(20L);
        wo.setStatus("IN_PROGRESS");
        wo.setDowntimeStart(LocalDateTime.now().minusMinutes(45));

        Equipment eq = new Equipment();
        eq.setId(10L);
        eq.setStatus("UNDER_MAINTENANCE");

        when(workOrderRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(wo));
        when(workOrderRepository.save(any(WorkOrder.class))).thenAnswer(inv -> inv.getArgument(0));
        when(workOrderRepository.existsByEquipmentIdAndStatusAndIdNot(10L, "IN_PROGRESS", 1L)).thenReturn(false);
        when(equipmentRepository.findById(10L)).thenReturn(Optional.of(eq));
        when(serviceLogRepository.findByWorkOrderIdOrderByCreatedAtAsc(1L)).thenReturn(List.of());

        WorkOrderDto dto = service.completeWorkOrder(1L, "Replaced seal", new BigDecimal("120.50"), 20L, false);

        assertEquals("COMPLETED", dto.getStatus());
        assertNotNull(dto.getDowntimeMinutes());
        assertTrue(dto.getDowntimeMinutes() >= 44);
        assertEquals("AVAILABLE", eq.getStatus());
        verify(equipmentRepository).save(eq);
    }
}
