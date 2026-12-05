package com.labresource.platform.notification.service;

import com.labresource.platform.equipment.websocket.EquipmentWebSocketHandler;
import com.labresource.platform.notification.dto.NotificationDto;
import com.labresource.platform.notification.entity.Notification;
import com.labresource.platform.notification.event.NotificationCreatedEvent;
import com.labresource.platform.notification.repository.NotificationRepository;
import com.labresource.platform.user.entity.Role;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.RoleRepository;
import com.labresource.platform.user.repository.UserRepository;
import com.labresource.platform.user.repository.UserRoleRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final RoleRepository roleRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final EquipmentWebSocketHandler webSocketHandler;

    public NotificationService(
            NotificationRepository notificationRepository,
            UserRepository userRepository,
            UserRoleRepository userRoleRepository,
            RoleRepository roleRepository,
            ApplicationEventPublisher eventPublisher,
            EquipmentWebSocketHandler webSocketHandler) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.roleRepository = roleRepository;
        this.eventPublisher = eventPublisher;
        this.webSocketHandler = webSocketHandler;
    }

    @Transactional
    public Notification createNotification(
            Long recipientId,
            String type,
            String title,
            String message,
            String referenceType,
            Long referenceId,
            boolean important) {
        if (recipientId == null) return null;
        Notification n = new Notification();
        n.setRecipientId(recipientId);
        n.setType(type);
        n.setTitle(title);
        n.setMessage(message);
        n.setReferenceType(referenceType);
        n.setReferenceId(referenceId);
        n.setImportant(important);
        n.setRead(false);
        n.setCreatedAt(LocalDateTime.now());
        Notification saved = notificationRepository.save(n);
        eventPublisher.publishEvent(new NotificationCreatedEvent(saved.getId(), recipientId));
        return saved;
    }

    @Transactional
    public void notifyInstitutionRole(
            Long institutionId,
            String roleName,
            String type,
            String title,
            String message,
            String referenceType,
            Long referenceId,
            boolean important) {
        if (institutionId == null) return;
        List<User> users = userRepository.findByInstitutionIdAndMembershipStatus(institutionId, "APPROVED");
        for (User u : users) {
            boolean hasRole = userRoleRepository.findByUserId(u.getId()).stream()
                    .map(ur -> roleRepository.findById(ur.getRoleId()))
                    .flatMap(Optional::stream)
                    .map(Role::getName)
                    .anyMatch(roleName::equalsIgnoreCase);
            if (hasRole) {
                createNotification(u.getId(), type, title, message, referenceType, referenceId, important);
            }
        }
    }

    @Transactional(readOnly = true)
    public NotificationDto.PageResponse getMyNotifications(
            Long userId, Boolean unreadOnly, String type, int page, int size) {
        List<Notification> all = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId);
        long unreadCount = all.stream().filter(n -> !n.isRead()).count();

        List<Notification> filtered = all.stream()
                .filter(n -> unreadOnly == null || !unreadOnly || !n.isRead())
                .filter(n -> type == null || type.isBlank() || type.equalsIgnoreCase(n.getType()))
                .toList();

        int safePage = Math.max(0, page);
        int safeSize = Math.max(1, size);
        int totalElements = filtered.size();
        int totalPages = totalElements == 0 ? 1 : (int) Math.ceil((double) totalElements / safeSize);
        int fromIdx = safePage * safeSize;
        List<NotificationDto> content = fromIdx >= totalElements
                ? Collections.emptyList()
                : filtered.subList(fromIdx, Math.min(fromIdx + safeSize, totalElements)).stream()
                .map(this::toDto)
                .toList();

        return NotificationDto.PageResponse.builder()
                .content(content)
                .page(safePage)
                .size(safeSize)
                .totalElements(totalElements)
                .totalPages(totalPages)
                .unreadCount(unreadCount)
                .build();
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(Long userId) {
        return notificationRepository.countByRecipientIdAndIsReadFalse(userId);
    }

    @Transactional
    public NotificationDto markAsRead(Long notificationId, Long userId) {
        Notification n = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found: " + notificationId));
        if (!Objects.equals(n.getRecipientId(), userId)) {
            throw new SecurityException("You can only access your own notifications");
        }
        if (!n.isRead()) {
            n.setRead(true);
            n.setReadAt(LocalDateTime.now());
            n = notificationRepository.save(n);
            pushUnreadCount(userId);
        }
        return toDto(n);
    }

    @Transactional
    public long markAllAsRead(Long userId) {
        List<Notification> list = notificationRepository.findByRecipientIdOrderByCreatedAtDesc(userId);
        int updated = 0;
        for (Notification n : list) {
            if (!n.isRead()) {
                n.setRead(true);
                notificationRepository.save(n);
                updated++;
            }
        }
        if (updated > 0) {
            pushUnreadCount(userId);
        }
        return 0L;
    }

    private void pushUnreadCount(Long userId) {
        try {
            long unread = notificationRepository.countByRecipientIdAndIsReadFalse(userId);
            webSocketHandler.sendUnreadCountToUser(userId, unread);
        } catch (Exception ignored) {
            // Non-fatal
        }
    }

    private NotificationDto toDto(Notification n) {
        return NotificationDto.builder()
                .id(n.getId())
                .recipientId(n.getRecipientId())
                .type(n.getType())
                .title(n.getTitle())
                .message(n.getMessage())
                .referenceType(n.getReferenceType())
                .referenceId(n.getReferenceId())
                .important(n.isImportant())
                .read(n.isRead())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
