package com.labresource.platform.notification.service;

import com.labresource.platform.notification.dto.NotificationDto;
import com.labresource.platform.notification.entity.NotificationPreference;
import com.labresource.platform.notification.entity.PushDeviceToken;
import com.labresource.platform.notification.repository.NotificationPreferenceRepository;
import com.labresource.platform.notification.repository.PushDeviceTokenRepository;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotificationPreferenceService {

    private final NotificationPreferenceRepository preferenceRepository;
    private final PushDeviceTokenRepository deviceTokenRepository;
    private final UserRepository userRepository;

    public NotificationPreferenceService(
            NotificationPreferenceRepository preferenceRepository,
            PushDeviceTokenRepository deviceTokenRepository,
            UserRepository userRepository) {
        this.preferenceRepository = preferenceRepository;
        this.deviceTokenRepository = deviceTokenRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public NotificationPreference getOrCreateEntity(Long userId) {
        return preferenceRepository.findByUserId(userId).orElseGet(() -> {
            NotificationPreference pref = new NotificationPreference();
            pref.setUserId(userId);
            pref.setEmailEnabled(true);
            pref.setSmsEnabled(false);
            pref.setPushEnabled(false);
            pref.setUpdatedAt(LocalDateTime.now());
            return preferenceRepository.save(pref);
        });
    }

    @Transactional(readOnly = true)
    public NotificationDto.PreferenceDto getPreferences(Long userId) {
        NotificationPreference pref = preferenceRepository.findByUserId(userId).orElseGet(() -> {
            NotificationPreference d = new NotificationPreference();
            d.setUserId(userId);
            d.setEmailEnabled(true);
            d.setSmsEnabled(false);
            d.setPushEnabled(false);
            return d;
        });
        User user = userRepository.findById(userId).orElse(null);
        String phone = user != null ? user.getPhoneNumber() : null;
        boolean hasPhone = phone != null && !phone.isBlank();

        return NotificationDto.PreferenceDto.builder()
                .userId(userId)
                .inAppEnabled(true)
                .emailEnabled(pref.isEmailEnabled())
                .smsEnabled(pref.isSmsEnabled())
                .pushEnabled(pref.isPushEnabled())
                .hasPhoneNumber(hasPhone)
                .phoneNumber(hasPhone ? phone : null)
                .updatedAt(pref.getUpdatedAt())
                .build();
    }

    @Transactional
    public NotificationDto.PreferenceDto updatePreferences(
            Long userId, boolean emailEnabled, boolean smsEnabled, boolean pushEnabled) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + userId));
        boolean hasPhone = user.getPhoneNumber() != null && !user.getPhoneNumber().isBlank();
        if (smsEnabled && !hasPhone) {
            throw new IllegalArgumentException("Please register a phone number in your Profile before enabling SMS notifications.");
        }

        NotificationPreference pref = getOrCreateEntity(userId);
        pref.setEmailEnabled(emailEnabled);
        pref.setSmsEnabled(smsEnabled);
        pref.setPushEnabled(pushEnabled);
        pref.setUpdatedAt(LocalDateTime.now());
        preferenceRepository.save(pref);

        return NotificationDto.PreferenceDto.builder()
                .userId(userId)
                .inAppEnabled(true)
                .emailEnabled(pref.isEmailEnabled())
                .smsEnabled(pref.isSmsEnabled())
                .pushEnabled(pref.isPushEnabled())
                .hasPhoneNumber(hasPhone)
                .phoneNumber(hasPhone ? user.getPhoneNumber() : null)
                .updatedAt(pref.getUpdatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public List<NotificationDto.DeviceTokenDto> listDevices(Long userId) {
        return deviceTokenRepository.findByUserIdOrderByLastUsedAtDesc(userId).stream()
                .map(d -> NotificationDto.DeviceTokenDto.builder()
                        .id(d.getId())
                        .token(d.getToken())
                        .platform(d.getPlatform())
                        .lastUsedAt(d.getLastUsedAt())
                        .build())
                .toList();
    }

    @Transactional
    public NotificationDto.DeviceTokenDto registerDevice(Long userId, String token, String platform) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Device push token is required");
        }
        String trimmedToken = token.trim();
        String normPlatform = (platform != null && !platform.isBlank()) ? platform.trim().toUpperCase() : "WEB";
        LocalDateTime now = LocalDateTime.now();

        PushDeviceToken entity = deviceTokenRepository.findByToken(trimmedToken).orElseGet(() -> {
            PushDeviceToken t = new PushDeviceToken();
            t.setToken(trimmedToken);
            t.setCreatedAt(now);
            return t;
        });
        entity.setUserId(userId);
        entity.setPlatform(normPlatform);
        entity.setLastUsedAt(now);
        PushDeviceToken saved = deviceTokenRepository.save(entity);

        return NotificationDto.DeviceTokenDto.builder()
                .id(saved.getId())
                .token(saved.getToken())
                .platform(saved.getPlatform())
                .lastUsedAt(saved.getLastUsedAt())
                .build();
    }

    @Transactional
    public void removeDevice(Long userId, String token) {
        if (token == null || token.isBlank()) return;
        deviceTokenRepository.deleteByUserIdAndToken(userId, token.trim());
    }
}
