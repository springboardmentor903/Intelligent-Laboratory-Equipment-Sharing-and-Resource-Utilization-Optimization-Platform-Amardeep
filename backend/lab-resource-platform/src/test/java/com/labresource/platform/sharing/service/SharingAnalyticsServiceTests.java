package com.labresource.platform.sharing.service;

import com.labresource.platform.booking.entity.Booking;
import com.labresource.platform.booking.repository.BookingRepository;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.institution.entity.Institution;
import com.labresource.platform.institution.repository.InstitutionRepository;
import com.labresource.platform.sharing.dto.*;
import com.labresource.platform.sharing.entity.SharingAgreement;
import com.labresource.platform.sharing.repository.SharingAgreementRepository;
import com.labresource.platform.utilization.entity.Utilization;
import com.labresource.platform.utilization.repository.UtilizationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SharingAnalyticsServiceTests {

    @Mock private UtilizationRepository utilizationRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private SharingAgreementRepository agreementRepository;
    @Mock private EquipmentRepository equipmentRepository;
    @Mock private InstitutionRepository institutionRepository;

    private SharingAnalyticsService service;

    @BeforeEach
    void setUp() {
        service = new SharingAnalyticsService(
                utilizationRepository, bookingRepository, agreementRepository,
                equipmentRepository, institutionRepository);
    }

    @Test
    void summaryCalculatesActualUsageFeesAndExpiringAgreements() {
        LocalDateTime now = LocalDateTime.now();
        SharingAgreement activeOwner = new SharingAgreement();
        activeOwner.setId(1L);
        activeOwner.setOwnerInstitutionId(10L);
        activeOwner.setPartnerInstitutionId(20L);
        activeOwner.setEquipmentId(100L);
        activeOwner.setStatus("ACTIVE");
        activeOwner.setAgreementEndDate(LocalDate.now().plusDays(10));

        Equipment eq = new Equipment();
        eq.setId(100L);
        eq.setInstitutionId(10L);
        eq.setName("Electron Microscope");
        eq.setAssetTag("EQ-100");

        Utilization sharedUtil = new Utilization();
        sharedUtil.setEquipmentId(100L);
        sharedUtil.setUsageType("SHARED");
        sharedUtil.setStartTime(now.minusHours(2));
        sharedUtil.setEndTime(now);

        Booking completed = new Booking();
        completed.setId(50L);
        completed.setSharingAgreementId(1L);
        completed.setEquipmentId(100L);
        completed.setStartTime(now.minusHours(3));
        completed.setEndTime(now.minusHours(1));
        completed.setStatus("COMPLETED");
        completed.setActualFee(new BigDecimal("250.00"));

        Booking pending = new Booking();
        pending.setId(51L);
        pending.setSharingAgreementId(1L);
        pending.setEquipmentId(100L);
        pending.setStartTime(now.minusHours(1));
        pending.setEndTime(now);
        pending.setStatus("CONFIRMED");
        pending.setEstimatedFee(new BigDecimal("100.00"));

        Institution inst10 = new Institution();
        inst10.setId(10L);
        inst10.setName("Inst A");

        when(agreementRepository.findByOwnerInstitutionIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(activeOwner));
        when(agreementRepository.findByPartnerInstitutionIdOrderByCreatedAtDesc(10L)).thenReturn(List.of());
        when(equipmentRepository.findAll()).thenReturn(List.of(eq));
        when(utilizationRepository.findAll()).thenReturn(List.of(sharedUtil));
        when(bookingRepository.findAll()).thenReturn(List.of(completed, pending));
        when(institutionRepository.findById(10L)).thenReturn(Optional.of(inst10));

        SharingAnalyticsSummaryDto summary = service.getSummary(10L, now.minusDays(7), now.plusDays(1));

        assertEquals(2.0, summary.getHoursProvided());
        assertEquals(0.0, summary.getHoursUsed());
        assertEquals(new BigDecimal("250.00"), summary.getFeesEarned());
        assertEquals(new BigDecimal("100.00"), summary.getExpectedFees());
        assertEquals(2L, summary.getBookingsUnderAgreements());
        assertEquals(1L, summary.getActiveAgreements());
        assertEquals(1L, summary.getPartnerCount());
        assertEquals(1L, summary.getAgreementsExpiringSoon());
        assertEquals(100.0, summary.getExternalSharePercent());
    }

    @Test
    void trendsIncludeEmptyPeriodsWithZeros() {
        LocalDateTime start = LocalDateTime.of(2026, 1, 1, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 3, 15, 0, 0);

        when(equipmentRepository.findAll()).thenReturn(List.of());
        when(agreementRepository.findAll()).thenReturn(List.of());
        when(bookingRepository.findAll()).thenReturn(List.of());

        List<SharingTrendDto> trends = service.getTrends(10L, "monthly", start, end);

        assertEquals(3, trends.size());
        assertEquals("2026-01", trends.get(0).getPeriod());
        assertEquals(0.0, trends.get(0).getHoursProvided());
        assertEquals(BigDecimal.ZERO, trends.get(0).getFeesEarned());
    }

    @Test
    void partnerAnalyticsSupportsSortingAndBalanceCalculation() {
        LocalDateTime now = LocalDateTime.now();
        SharingAgreement ag = new SharingAgreement();
        ag.setId(1L);
        ag.setOwnerInstitutionId(10L);
        ag.setPartnerInstitutionId(20L);
        ag.setEquipmentId(100L);
        ag.setStatus("ACTIVE");

        SharingAgreement ag2 = new SharingAgreement();
        ag2.setId(2L);
        ag2.setOwnerInstitutionId(30L);
        ag2.setPartnerInstitutionId(10L);
        ag2.setEquipmentId(200L);
        ag2.setStatus("ACTIVE");

        Booking b1 = new Booking();
        b1.setId(1L);
        b1.setSharingAgreementId(1L);
        b1.setEquipmentId(100L);
        b1.setStartTime(now.minusHours(2));
        b1.setEndTime(now);
        b1.setStatus("COMPLETED");
        b1.setActualFee(new BigDecimal("300.00"));

        Booking b2 = new Booking();
        b2.setId(2L);
        b2.setSharingAgreementId(2L);
        b2.setEquipmentId(200L);
        b2.setStartTime(now.minusHours(1));
        b2.setEndTime(now);
        b2.setStatus("COMPLETED");
        b2.setActualFee(new BigDecimal("120.00"));

        Institution inst20 = new Institution();
        inst20.setId(20L);
        inst20.setName("Beta Lab");
        Institution inst30 = new Institution();
        inst30.setId(30L);
        inst30.setName("Alpha Lab");

        when(equipmentRepository.findAll()).thenReturn(List.of());
        when(agreementRepository.findByOwnerInstitutionIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(ag));
        when(agreementRepository.findByPartnerInstitutionIdOrderByCreatedAtDesc(10L)).thenReturn(List.of(ag2));
        when(bookingRepository.findAll()).thenReturn(List.of(b1, b2));
        when(institutionRepository.findById(20L)).thenReturn(Optional.of(inst20));
        when(institutionRepository.findById(30L)).thenReturn(Optional.of(inst30));

        List<PartnerAnalyticsDto> partners = service.getPartnerAnalytics(
                10L, now.minusDays(7), now.plusDays(1), "balance", "asc", 0, 10);

        assertEquals(2, partners.size());
        assertEquals("Alpha Lab", partners.get(0).getPartnerInstitutionName());
        assertEquals(new BigDecimal("-120.00"), partners.get(0).getBalance());
        assertEquals("Beta Lab", partners.get(1).getPartnerInstitutionName());
        assertEquals(new BigDecimal("300.00"), partners.get(1).getBalance());
    }
}

