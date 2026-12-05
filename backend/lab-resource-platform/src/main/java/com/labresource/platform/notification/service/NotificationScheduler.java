package com.labresource.platform.notification.service;

import com.labresource.platform.booking.entity.Booking;
import com.labresource.platform.booking.repository.BookingRepository;
import com.labresource.platform.calibration.entity.CalibrationRecord;
import com.labresource.platform.calibration.repository.CalibrationRecordRepository;
import com.labresource.platform.calibration.service.CalibrationTrackingService;
import com.labresource.platform.equipment.entity.Equipment;
import com.labresource.platform.equipment.repository.EquipmentRepository;
import com.labresource.platform.notification.entity.Notification;
import com.labresource.platform.notification.event.NotificationCreatedEvent;
import com.labresource.platform.notification.repository.NotificationDeliveryRepository;
import com.labresource.platform.notification.repository.NotificationRepository;
import com.labresource.platform.user.entity.Role;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.RoleRepository;
import com.labresource.platform.user.repository.UserRepository;
import com.labresource.platform.user.repository.UserRoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;

@Component
public class NotificationScheduler {

    private static final Logger log = LoggerFactory.getLogger(NotificationScheduler.class);
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z");

    private final NotificationDeliveryService deliveryService;
    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final BookingRepository bookingRepository;
    private final EquipmentRepository equipmentRepository;
    private final CalibrationRecordRepository calibrationRepository;
    private final CalibrationTrackingService calibrationTrackingService;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RoleRepository roleRepository;

    public NotificationScheduler(
            NotificationDeliveryService deliveryService,
            NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository,
            ApplicationEventPublisher eventPublisher,
            BookingRepository bookingRepository,
            EquipmentRepository equipmentRepository,
            CalibrationRecordRepository calibrationRepository,
            CalibrationTrackingService calibrationTrackingService,
            NotificationService notificationService,
            UserRepository userRepository,
            UserRoleRepository userRoleRepository,
            RoleRepository roleRepository) {
        this.deliveryService = deliveryService;
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.eventPublisher = eventPublisher;
        this.bookingRepository = bookingRepository;
        this.equipmentRepository = equipmentRepository;
        this.calibrationRepository = calibrationRepository;
        this.calibrationTrackingService = calibrationTrackingService;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.roleRepository = roleRepository;
    }

    /** Retry failed deliveries every 5 minutes (up to 3 attempts). */
    @Scheduled(fixedRate = 300000)
    public void runDeliveryRetryJob() {
        try {
            deliveryService.retryFailedDeliveries();
        } catch (Exception ex) {
            log.error("Notification delivery retry job failed", ex);
        }
    }

    /** Pickup job every 2 minutes: republish notifications > 2 minutes old with no delivery record. */
    @Scheduled(fixedRate = 120000)
    public void runOrphanPickupJob() {
        try {
            LocalDateTime cutoff = LocalDateTime.now().minusMinutes(2);
            for (Notification n : notificationRepository.findByCreatedAtBefore(cutoff)) {
                if (!deliveryRepository.existsByNotificationId(n.getId())) {
                    eventPublisher.publishEvent(new NotificationCreatedEvent(n.getId(), n.getRecipientId()));
                }
            }
        } catch (Exception ex) {
            log.error("Notification pickup job failed", ex);
        }
    }

    /** Every 5 minutes: notify booking owner 60 minutes before booking starts. */
    @Scheduled(cron = "0 */5 * * * *")
    public void runBookingReminderJob() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime windowEnd = now.plusMinutes(60);
        List<Booking> upcoming = bookingRepository.findAll().stream()
                .filter(b -> "CONFIRMED".equalsIgnoreCase(b.getStatus()) || "APPROVED".equalsIgnoreCase(b.getStatus()))
                .filter(b -> b.getStartTime() != null && b.getStartTime().isAfter(now) && !b.getStartTime().isAfter(windowEnd))
                .toList();

        for (Booking b : upcoming) {
            try {
                if (notificationRepository.existsByRecipientIdAndTypeAndReferenceId(
                        b.getUserId(), "BOOKING_REMINDER", b.getId())) {
                    continue;
                }
                String eqName = equipmentRepository.findById(b.getEquipmentId())
                        .map(Equipment::getName).orElse("Equipment #" + b.getEquipmentId());
                String formattedTime = b.getStartTime().atZone(ZoneId.systemDefault()).format(TIME_FMT);
                notificationService.createNotification(
                        b.getUserId(),
                        "BOOKING_REMINDER",
                        "Upcoming Booking Reminder",
                        "Your booking for " + eqName + " starts at " + formattedTime + ".",
                        "BOOKING",
                        b.getId(),
                        false
                );
            } catch (Exception ex) {
                log.warn("Booking reminder failed for booking {}: {}", b.getId(), ex.getMessage());
            }
        }
    }

    /** Daily at 6:00 AM: notify Lab Managers once for each expired calibration record. */
    @Scheduled(cron = "0 0 6 * * *")
    public void runCalibrationExpiryJob() {
        LocalDate today = LocalDate.now();
        for (Equipment eq : equipmentRepository.findAll()) {
            if ("RETIRED".equalsIgnoreCase(eq.getStatus())) continue;
            try {
                List<CalibrationRecord> recs = calibrationRepository.findByEquipment_IdOrderByCalibrationDateDesc(eq.getId());
                if (recs.isEmpty()) continue;
                CalibrationRecord latest = recs.get(0);
                if (!"EXPIRED".equals(calibrationTrackingService.calculateCalibrationState(latest.getNextDueDate(), today))) {
                    continue;
                }
                for (User manager : findLabManagers(eq.getInstitutionId())) {
                    if (notificationRepository.existsByRecipientIdAndTypeAndReferenceId(
                            manager.getId(), "CALIBRATION_EXPIRED", latest.getId())) {
                        continue;
                    }
                    notificationService.createNotification(
                            manager.getId(),
                            "CALIBRATION_EXPIRED",
                            "Calibration Expired: " + eq.getName(),
                            eq.getName() + " calibration expired on " + latest.getNextDueDate() + ". Please schedule recalibration.",
                            "EQUIPMENT",
                            eq.getId(),
                            true
                    );
                }
            } catch (Exception ex) {
                log.warn("Calibration expiry alert failed for equipment {}: {}", eq.getId(), ex.getMessage());
            }
        }
    }

    /** Daily at 6:30 AM: notify Lab Managers at most once a week for idle equipment. */
    @Scheduled(cron = "0 30 6 * * *")
    public void runIdleEquipmentAlertJob() {
        LocalDateTime twoWeeksAgo = LocalDateTime.now().minusDays(14);
        LocalDateTime oneWeekAgo = LocalDateTime.now().minusDays(7);

        for (Equipment eq : equipmentRepository.findAll()) {
            if (!"AVAILABLE".equalsIgnoreCase(eq.getStatus())) continue;
            try {
                boolean hasRecentBooking = bookingRepository.findAll().stream()
                        .filter(b -> eq.getId().equals(b.getEquipmentId()))
                        .anyMatch(b -> b.getEndTime() != null && b.getEndTime().isAfter(twoWeeksAgo));
                if (hasRecentBooking) continue;

                for (User manager : findLabManagers(eq.getInstitutionId())) {
                    if (notificationRepository.existsByRecipientIdAndTypeAndReferenceIdAndCreatedAtAfter(
                            manager.getId(), "IDLE_EQUIPMENT_ALERT", eq.getId(), oneWeekAgo)) {
                        continue;
                    }
                    notificationService.createNotification(
                            manager.getId(),
                            "IDLE_EQUIPMENT_ALERT",
                            "Idle Equipment Alert: " + eq.getName(),
                            eq.getName() + " has had no bookings in the last 14 days.",
                            "EQUIPMENT",
                            eq.getId(),
                            false
                    );
                }
            } catch (Exception ex) {
                log.warn("Idle equipment alert failed for equipment {}: {}", eq.getId(), ex.getMessage());
            }
        }
    }

    private List<User> findLabManagers(Long institutionId) {
        if (institutionId == null) return List.of();
        return userRepository.findByInstitutionIdAndMembershipStatus(institutionId, "APPROVED").stream()
                .filter(u -> userRoleRepository.findByUserId(u.getId()).stream()
                        .map(ur -> roleRepository.findById(ur.getRoleId()))
                        .flatMap(Optional::stream)
                        .map(Role::getName)
                        .anyMatch("LAB_MANAGER"::equalsIgnoreCase))
                .toList();
    }
}
