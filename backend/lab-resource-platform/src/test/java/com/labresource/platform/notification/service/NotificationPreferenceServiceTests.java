package com.labresource.platform.notification.service;

import com.labresource.platform.notification.dto.NotificationDto;
import com.labresource.platform.notification.entity.NotificationPreference;
import com.labresource.platform.notification.entity.PushDeviceToken;
import com.labresource.platform.notification.repository.NotificationPreferenceRepository;
import com.labresource.platform.notification.repository.PushDeviceTokenRepository;
import com.labresource.platform.user.entity.User;
import com.labresource.platform.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationPreferenceServiceTests {

    @Mock private NotificationPreferenceRepository preferenceRepository;
    @Mock private PushDeviceTokenRepository deviceTokenRepository;
    @Mock private UserRepository userRepository;

    private NotificationPreferenceService service;

    @BeforeEach
    void setUp() {
        service = new NotificationPreferenceService(preferenceRepository, deviceTokenRepository, userRepository);
    }

    @Test
    void defaultsAreEmailOnSmsOffPushOffInAppAlwaysOn() {
        when(preferenceRepository.findByUserId(5L)).thenReturn(Optional.empty());
        when(userRepository.findById(5L)).thenReturn(Optional.empty());

        NotificationDto.PreferenceDto dto = service.getPreferences(5L);

        assertTrue(dto.isInAppEnabled());
        assertTrue(dto.isEmailEnabled());
        assertFalse(dto.isSmsEnabled());
        assertFalse(dto.isPushEnabled());
    }

    @Test
    void preventsEnablingSmsWithoutRegisteredPhoneNumber() {
        User u = new User();
        u.setId(5L);
        u.setPhoneNumber(null);

        when(userRepository.findById(5L)).thenReturn(Optional.of(u));

        assertThrows(IllegalArgumentException.class,
                () -> service.updatePreferences(5L, true, true, false));
    }

    @Test
    void registersAndUpdatesPushDeviceToken() {
        when(deviceTokenRepository.findByToken("fcm-token-123")).thenReturn(Optional.empty());
        when(deviceTokenRepository.save(any(PushDeviceToken.class))).thenAnswer(inv -> {
            PushDeviceToken t = inv.getArgument(0);
            t.setId(7L);
            return t;
        });

        NotificationDto.DeviceTokenDto dto = service.registerDevice(5L, "fcm-token-123", "web");

        assertEquals(7L, dto.getId());
        assertEquals("WEB", dto.getPlatform());
        assertEquals("fcm-token-123", dto.getToken());
    }
}
