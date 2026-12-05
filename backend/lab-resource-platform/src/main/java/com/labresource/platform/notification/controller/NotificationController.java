package com.labresource.platform.notification.controller;

import com.labresource.platform.common.security.ResourceAccessPolicy;
import com.labresource.platform.notification.dto.NotificationDto;
import com.labresource.platform.notification.service.NotificationPreferenceService;
import com.labresource.platform.notification.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
@PreAuthorize("isAuthenticated()")
public class NotificationController {

    private final NotificationService notificationService;
    private final NotificationPreferenceService preferenceService;
    private final ResourceAccessPolicy resourceAccess;

    public NotificationController(
            NotificationService notificationService,
            NotificationPreferenceService preferenceService,
            ResourceAccessPolicy resourceAccess) {
        this.notificationService = notificationService;
        this.preferenceService = preferenceService;
        this.resourceAccess = resourceAccess;
    }

    @GetMapping
    public ResponseEntity<NotificationDto.PageResponse> listMyNotifications(
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication auth) {
        return ResponseEntity.ok(notificationService.getMyNotifications(
                resourceAccess.currentUserId(auth), unreadOnly, type, page, size));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<Map<String, Long>> getUnreadCount(Authentication auth) {
        long count = notificationService.getUnreadCount(resourceAccess.currentUserId(auth));
        return ResponseEntity.ok(Map.of("unreadCount", count));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationDto> markAsRead(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(notificationService.markAsRead(id, resourceAccess.currentUserId(auth)));
    }

    @PatchMapping("/read-all")
    public ResponseEntity<Map<String, Long>> markAllAsRead(Authentication auth) {
        long count = notificationService.markAllAsRead(resourceAccess.currentUserId(auth));
        return ResponseEntity.ok(Map.of("unreadCount", count));
    }

    @GetMapping("/preferences")
    public ResponseEntity<NotificationDto.PreferenceDto> getPreferences(Authentication auth) {
        return ResponseEntity.ok(preferenceService.getPreferences(resourceAccess.currentUserId(auth)));
    }

    @PutMapping("/preferences")
    public ResponseEntity<NotificationDto.PreferenceDto> updatePreferences(
            @RequestBody Map<String, Object> body,
            Authentication auth) {
        boolean email = body.get("emailEnabled") == null || Boolean.parseBoolean(body.get("emailEnabled").toString());
        boolean sms = body.get("smsEnabled") != null && Boolean.parseBoolean(body.get("smsEnabled").toString());
        boolean push = body.get("pushEnabled") != null && Boolean.parseBoolean(body.get("pushEnabled").toString());
        return ResponseEntity.ok(preferenceService.updatePreferences(
                resourceAccess.currentUserId(auth), email, sms, push));
    }

    @GetMapping("/devices")
    public ResponseEntity<List<NotificationDto.DeviceTokenDto>> listDevices(Authentication auth) {
        return ResponseEntity.ok(preferenceService.listDevices(resourceAccess.currentUserId(auth)));
    }

    @PostMapping("/devices")
    public ResponseEntity<NotificationDto.DeviceTokenDto> registerDevice(
            @RequestBody Map<String, String> body,
            Authentication auth) {
        return ResponseEntity.ok(preferenceService.registerDevice(
                resourceAccess.currentUserId(auth), body.get("token"), body.get("platform")));
    }

    @DeleteMapping("/devices")
    public ResponseEntity<Void> removeDevice(
            @RequestParam(required = false) String token,
            @RequestBody(required = false) Map<String, String> body,
            Authentication auth) {
        String resolved = token != null ? token : (body != null ? body.get("token") : null);
        preferenceService.removeDevice(resourceAccess.currentUserId(auth), resolved);
        return ResponseEntity.noContent().build();
    }
}
