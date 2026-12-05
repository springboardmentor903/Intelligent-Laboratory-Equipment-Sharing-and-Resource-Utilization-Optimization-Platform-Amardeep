package com.labresource.platform.notification.service;

import com.labresource.platform.equipment.websocket.EquipmentWebSocketHandler;
import com.labresource.platform.notification.dto.NotificationDto;
import com.labresource.platform.notification.entity.Notification;
import com.labresource.platform.notification.event.NotificationCreatedEvent;
import com.labresource.platform.notification.repository.NotificationRepository;
import com.labresource.platform.user.repository.RoleRepository;
import com.labresource.platform.user.repository.UserRepository;
import com.labresource.platform.user.repository.UserRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTests {

    @Mock private NotificationRepository notificationRepository;
    @Mock private UserRepository userRepository;
    @Mock private UserRoleRepository userRoleRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private EquipmentWebSocketHandler webSocketHandler;

    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(
                notificationRepository, userRepository, userRoleRepository,
                roleRepository, eventPublisher, webSocketHandler);
    }

    @Test
    void createsInAppNotificationAndPublishesEvent() {
        when(notificationRepository.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            n.setId(42L);
            return n;
        });

        Notification created = service.createNotification(
                5L, "BOOKING_CONFIRMED", "Confirmed", "Booking #1 confirmed", "BOOKING", 1L, false);

        assertNotNull(created);
        assertEquals(42L, created.getId());
        assertFalse(created.isRead());
        verify(eventPublisher).publishEvent(new NotificationCreatedEvent(42L, 5L));
    }

    @Test
    void blocksMarkingAnotherUsersNotificationAsRead() {
        Notification n = new Notification();
        n.setId(10L);
        n.setRecipientId(5L);

        when(notificationRepository.findById(10L)).thenReturn(Optional.of(n));

        assertThrows(SecurityException.class, () -> service.markAsRead(10L, 99L));
        verify(notificationRepository, never()).save(any());
    }

    @Test
    void filtersUnreadAndReturnsUnreadCount() {
        Notification n1 = new Notification();
        n1.setId(1L);
        n1.setRecipientId(5L);
        n1.setType("BOOKING_CONFIRMED");
        n1.setRead(false);

        Notification n2 = new Notification();
        n2.setId(2L);
        n2.setRecipientId(5L);
        n2.setType("WAITLIST_OFFER");
        n2.setRead(true);

        when(notificationRepository.findByRecipientIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(n1, n2));

        NotificationDto.PageResponse res = service.getMyNotifications(5L, true, null, 0, 10);

        assertEquals(1, res.getUnreadCount());
        assertEquals(1, res.getContent().size());
        assertEquals("BOOKING_CONFIRMED", res.getContent().get(0).getType());
    }
}
