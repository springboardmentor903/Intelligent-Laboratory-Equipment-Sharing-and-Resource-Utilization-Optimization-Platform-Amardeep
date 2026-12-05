package com.labresource.platform.notification.repository;

import com.labresource.platform.notification.entity.NotificationDelivery;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationDeliveryRepository extends JpaRepository<NotificationDelivery, Long> {
    Optional<NotificationDelivery> findByNotificationIdAndChannel(Long notificationId, String channel);
    List<NotificationDelivery> findByStatusAndAttemptCountLessThan(String status, int maxAttempts);
    boolean existsByNotificationId(Long notificationId);
}
