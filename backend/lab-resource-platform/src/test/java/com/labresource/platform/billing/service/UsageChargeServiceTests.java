package com.labresource.platform.billing.service;

import com.labresource.platform.billing.entity.UsageCharge;
import com.labresource.platform.billing.repository.UsageChargeRepository;
import com.labresource.platform.booking.entity.Booking;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.institution.repository.DepartmentRepository;
import com.labresource.platform.institution.repository.InstitutionRepository;
import com.labresource.platform.sharing.repository.SharingAgreementRepository;
import com.labresource.platform.sharing.service.SharingFeeService;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import com.labresource.platform.utilization.entity.Utilization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UsageChargeServiceTests {

    @Mock private UsageChargeRepository chargeRepository;
    @Mock private EquipmentRepository equipmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private InstitutionRepository institutionRepository;
    @Mock private SharingAgreementRepository sharingAgreementRepository;

    private UsageChargeService service;

    @BeforeEach
    void setUp() {
        service = new UsageChargeService(
                chargeRepository, equipmentRepository, userRepository,
                departmentRepository, institutionRepository, sharingAgreementRepository,
                new SharingFeeService(), new BigDecimal("25.00"));
    }

    @Test
    void createsInternalChargeFromActualMinutes() {
        Booking booking = new Booking();
        booking.setId(1L);
        booking.setEquipmentId(10L);
        booking.setUserId(5L);
        booking.setStatus("COMPLETED");
        booking.setStartTime(LocalDateTime.now().minusHours(2));
        booking.setEndTime(LocalDateTime.now());
        booking.setFeePerHour(new BigDecimal("40.00"));

        Utilization usage = new Utilization();
        usage.setStartTime(LocalDateTime.now().minusMinutes(90));
        usage.setEndTime(LocalDateTime.now());

        Equipment eq = new Equipment();
        eq.setId(10L);
        eq.setInstitutionId(1L);

        User u = new User();
        u.setId(5L);
        u.setInstitutionId(1L);
        u.setDepartmentId(3L);

        when(chargeRepository.existsByBookingId(1L)).thenReturn(false);
        when(userRepository.findById(5L)).thenReturn(Optional.of(u));
        when(chargeRepository.save(any(UsageCharge.class))).thenAnswer(inv -> inv.getArgument(0));

        Optional<UsageCharge> res = service.createChargeForCompletedBooking(booking, usage, eq);

        assertTrue(res.isPresent());
        UsageCharge c = res.get();
        assertEquals("INTERNAL", c.getChargeType());
        assertEquals(90L, c.getActualMinutes());
        assertEquals(new BigDecimal("40.00"), c.getHourlyRateSnapshot());
        assertEquals(new BigDecimal("60.00"), c.getAmount());
        assertEquals("PENDING", c.getStatus());
    }

    @Test
    void marksUnassignedUsersAsUnbilled() {
        Booking booking = new Booking();
        booking.setId(2L);
        booking.setEquipmentId(10L);
        booking.setUserId(6L);
        booking.setStatus("COMPLETED");

        Utilization usage = new Utilization();
        usage.setStartTime(LocalDateTime.now().minusMinutes(60));
        usage.setEndTime(LocalDateTime.now());

        Equipment eq = new Equipment();
        eq.setId(10L);
        eq.setInstitutionId(1L);

        User u = new User();
        u.setId(6L);
        u.setInstitutionId(null);

        when(chargeRepository.existsByBookingId(2L)).thenReturn(false);
        when(userRepository.findById(6L)).thenReturn(Optional.of(u));
        when(chargeRepository.save(any(UsageCharge.class))).thenAnswer(inv -> inv.getArgument(0));

        UsageCharge c = service.createChargeForCompletedBooking(booking, usage, eq).orElseThrow();
        assertEquals("UNASSIGNED", c.getChargeType());
        assertEquals("UNBILLED", c.getStatus());
    }

    @Test
    void skipsZeroUsageOrCancelledBooking() {
        Booking cancelled = new Booking();
        cancelled.setId(3L);
        cancelled.setStatus("CANCELLED");

        assertTrue(service.createChargeForCompletedBooking(cancelled, null, new Equipment()).isEmpty());
        verify(chargeRepository, never()).save(any());
    }
}
