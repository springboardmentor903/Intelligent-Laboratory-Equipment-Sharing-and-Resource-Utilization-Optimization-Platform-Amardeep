package com.labresource.platform.dashboard.dto;

import com.labresource.platform.notification.dto.NotificationDto;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Data
@Builder
public class ResearcherDashboardDto {
    private List<UpcomingBookingItem> upcomingBookings;
    private Map<String, Long> equipmentAvailabilityByStatus;
    private UsageSummary90d usageSummary;
    private WaitlistSummary waitlist;
    private long unreadNotificationCount;
    private List<NotificationDto> latestNotifications;
    private List<RecommendedEquipmentItem> recommendedEquipment;

    @Data
    @Builder
    public static class UpcomingBookingItem {
        private Long bookingId;
        private Long equipmentId;
        private String equipmentName;
        private String status;
        private LocalDateTime startTime;
        private LocalDateTime endTime;
    }

    @Data
    @Builder
    public static class UsageSummary90d {
        private Map<String, Long> bookingsByStatus;
        private double hoursUsed;
        private long noShowCount;
        private BigDecimal usageCost;
    }

    @Data
    @Builder
    public static class WaitlistSummary {
        private long waitingCount;
        private long offeredCount;
        private List<WaitlistOfferItem> offers;
    }

    @Data
    @Builder
    public static class WaitlistOfferItem {
        private Long waitlistId;
        private Long equipmentId;
        private String equipmentName;
        private LocalDateTime requestedStartTime;
        private LocalDateTime requestedEndTime;
        private LocalDateTime expiresAt;
    }

    @Data
    @Builder
    public static class RecommendedEquipmentItem {
        private Long equipmentId;
        private String name;
        private String assetTag;
        private String category;
        private String labLocation;
        private double recentUtilizationPercent;
        private String reason;
    }
}
