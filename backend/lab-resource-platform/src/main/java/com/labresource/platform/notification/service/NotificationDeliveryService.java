package com.labresource.platform.notification.service;

import com.labresource.platform.equipment.websocket.EquipmentWebSocketHandler;
import com.labresource.platform.notification.entity.Notification;
import com.labresource.platform.notification.entity.NotificationDelivery;
import com.labresource.platform.notification.entity.NotificationPreference;
import com.labresource.platform.notification.entity.PushDeviceToken;
import com.labresource.platform.notification.event.NotificationCreatedEvent;
import com.labresource.platform.notification.repository.NotificationDeliveryRepository;
import com.labresource.platform.notification.repository.NotificationPreferenceRepository;
import com.labresource.platform.notification.repository.NotificationRepository;
import com.labresource.platform.notification.repository.PushDeviceTokenRepository;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(NotificationDeliveryService.class);
    public static final int MAX_RETRY_ATTEMPTS = 3;

    private final NotificationRepository notificationRepository;
    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final PushDeviceTokenRepository deviceTokenRepository;
    private final UserRepository userRepository;
    private final EquipmentWebSocketHandler webSocketHandler;

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Value("${app.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${app.oauth.google.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    public NotificationDeliveryService(
            NotificationRepository notificationRepository,
            NotificationDeliveryRepository deliveryRepository,
            NotificationPreferenceRepository preferenceRepository,
            PushDeviceTokenRepository deviceTokenRepository,
            UserRepository userRepository,
            EquipmentWebSocketHandler webSocketHandler) {
        this.notificationRepository = notificationRepository;
        this.deliveryRepository = deliveryRepository;
        this.preferenceRepository = preferenceRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.userRepository = userRepository;
        this.webSocketHandler = webSocketHandler;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotificationCreated(NotificationCreatedEvent event) {
        if (event == null || event.notificationId() == null) return;
        try {
            long unread = notificationRepository.countByRecipientIdAndIsReadFalse(event.recipientId());
            webSocketHandler.sendUnreadCountToUser(event.recipientId(), unread);
        } catch (Exception ex) {
            log.debug("WebSocket unread count push skipped: {}", ex.getMessage());
        }
        processNotificationChannels(event.notificationId());
    }

    @Transactional
    public void processNotificationChannels(Long notificationId) {
        Notification notification = notificationRepository.findById(notificationId).orElse(null);
        if (notification == null) return;

        User recipient = userRepository.findById(notification.getRecipientId()).orElse(null);
        if (recipient == null) return;

        NotificationPreference pref = preferenceRepository.findByUserId(recipient.getId())
                .orElseGet(() -> {
                    NotificationPreference d = new NotificationPreference();
                    d.setUserId(recipient.getId());
                    d.setEmailEnabled(true);
                    d.setSmsEnabled(false);
                    d.setPushEnabled(false);
                    return d;
                });

        deliverChannel(notification, recipient, pref, "EMAIL");
        deliverChannel(notification, recipient, pref, "SMS");
        deliverChannel(notification, recipient, pref, "PUSH");
    }

    @Transactional
    public void retryFailedDeliveries() {
        List<NotificationDelivery> failed = deliveryRepository
                .findByStatusAndAttemptCountLessThan("FAILED", MAX_RETRY_ATTEMPTS);
        for (NotificationDelivery d : failed) {
            try {
                Notification notification = notificationRepository.findById(d.getNotificationId()).orElse(null);
                if (notification == null) continue;
                User recipient = userRepository.findById(notification.getRecipientId()).orElse(null);
                if (recipient == null) continue;
                NotificationPreference pref = preferenceRepository.findByUserId(recipient.getId()).orElse(null);
                deliverChannel(notification, recipient, pref, d.getChannel());
            } catch (Exception ex) {
                log.warn("Retry delivery {} failed: {}", d.getId(), ex.getMessage());
            }
        }
    }

    public void deliverChannel(
            Notification notification, User recipient, NotificationPreference pref, String channel) {
        NotificationDelivery delivery = deliveryRepository
                .findByNotificationIdAndChannel(notification.getId(), channel)
                .orElseGet(() -> {
                    NotificationDelivery d = new NotificationDelivery();
                    d.setNotificationId(notification.getId());
                    d.setChannel(channel);
                    d.setStatus("PENDING");
                    d.setCreatedAt(LocalDateTime.now());
                    return d;
                });

        // Idempotency guard: already finalized (SENT or SKIPPED)
        if ("SENT".equalsIgnoreCase(delivery.getStatus()) || "SKIPPED".equalsIgnoreCase(delivery.getStatus())) {
            return;
        }
        if ("FAILED".equalsIgnoreCase(delivery.getStatus()) && delivery.getAttemptCount() >= MAX_RETRY_ATTEMPTS) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        delivery.setAttemptCount(delivery.getAttemptCount() + 1);
        delivery.setUpdatedAt(now);

        try {
            switch (channel) {
                case "EMAIL" -> {
                    boolean enabled = pref == null || pref.isEmailEnabled();
                    if (!enabled || recipient.getEmail() == null || recipient.getEmail().isBlank()) {
                        delivery.setStatus("SKIPPED");
                    } else if (mailEnabled && mailSender != null) {
                        SimpleMailMessage msg = new SimpleMailMessage();
                        msg.setTo(recipient.getEmail());
                        msg.setSubject("[LabResource] " + notification.getTitle());
                        msg.setText(notification.getMessage() + "\n\nOpen: " + frontendUrl + resolveLink(notification));
                        mailSender.send(msg);
                        delivery.setStatus("SENT");
                        delivery.setSentAt(now);
                    } else {
                        // Mail disabled in dev environment; mark SKIPPED safely
                        delivery.setStatus("SKIPPED");
                        delivery.setLastError("Email delivery disabled (app.mail.enabled=false)");
                    }
                }
                case "SMS" -> {
                    boolean enabled = pref != null && pref.isSmsEnabled();
                    boolean hasPhone = recipient.getPhoneNumber() != null && !recipient.getPhoneNumber().isBlank();
                    if (!enabled || !hasPhone) {
                        delivery.setStatus("SKIPPED");
                    } else {
                        log.info("[SMS] To {} ({}): {} - {}", recipient.getPhoneNumber(),
                                notification.getType(), notification.getTitle(), notification.getMessage());
                        delivery.setStatus("SENT");
                        delivery.setSentAt(now);
                    }
                }
                case "PUSH" -> {
                    boolean enabled = pref != null && pref.isPushEnabled();
                    List<PushDeviceToken> tokens = deviceTokenRepository.findByUserIdOrderByLastUsedAtDesc(recipient.getId());
                    if (!enabled || tokens.isEmpty()) {
                        delivery.setStatus("SKIPPED");
                    } else {
                        log.info("[PUSH] To {} device(s) for user {}: {}", tokens.size(), recipient.getId(), notification.getTitle());
                        delivery.setStatus("SENT");
                        delivery.setSentAt(now);
                    }
                }
                default -> delivery.setStatus("SKIPPED");
            }
        } catch (Exception ex) {
            delivery.setStatus("FAILED");
            delivery.setLastError(ex.getMessage() != null
                    ? ex.getMessage().substring(0, Math.min(480, ex.getMessage().length()))
                    : "Delivery failed");
        }
        deliveryRepository.save(delivery);
    }

    private String resolveLink(Notification n) {
        if (n.getReferenceType() == null) return "/notifications";
        return switch (n.getReferenceType().toUpperCase()) {
            case "BOOKING" -> "/bookings/" + n.getReferenceId();
            case "WAITLIST" -> "/waitlist";
            case "WORK_ORDER" -> "/maintenance/work-orders/" + n.getReferenceId();
            case "EQUIPMENT" -> "/equipment";
            case "SHARING_REQUEST" -> "/sharing/requests";
            case "AGREEMENT" -> "/sharing/agreements";
            default -> "/notifications";
        };
    }
}
