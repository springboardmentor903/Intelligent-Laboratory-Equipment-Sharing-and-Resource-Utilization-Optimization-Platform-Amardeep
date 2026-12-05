package com.labresource.platform.notification.event;

public record NotificationCreatedEvent(Long notificationId, Long recipientId) {
}
