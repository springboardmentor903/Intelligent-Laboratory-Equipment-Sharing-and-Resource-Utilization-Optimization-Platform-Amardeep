package com.labresource.platform.notification.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class NotificationDto {
    private Long id;
    private Long recipientId;
    private String type;
    private String title;
    private String message;
    private String referenceType;
    private Long referenceId;
    private boolean important;
    private boolean read;
    private LocalDateTime createdAt;

    @Data
    @Builder
    public static class PageResponse {
        private List<NotificationDto> content;
        private int page;
        private int size;
        private long totalElements;
        private int totalPages;
        private long unreadCount;
    }

    @Data
    @Builder
    public static class PreferenceDto {
        private Long userId;
        private boolean inAppEnabled;
        private boolean emailEnabled;
        private boolean smsEnabled;
        private boolean pushEnabled;
        private boolean hasPhoneNumber;
        private String phoneNumber;
        private LocalDateTime updatedAt;
    }

    @Data
    @Builder
    public static class DeviceTokenDto {
        private Long id;
        private String token;
        private String platform;
        private LocalDateTime lastUsedAt;
    }
}
