package com.labresource.platform.notification.repository;

import com.labresource.platform.notification.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByRecipientIdOrderByCreatedAtDesc(Long recipientId);
    long countByRecipientIdAndIsReadFalse(Long recipientId);
    boolean existsByRecipientIdAndTypeAndReferenceId(Long recipientId, String type, Long referenceId);
    boolean existsByRecipientIdAndTypeAndReferenceIdAndCreatedAtAfter(Long recipientId, String type, Long referenceId, LocalDateTime after);
    List<Notification> findByCreatedAtBefore(LocalDateTime cutoff);
}
