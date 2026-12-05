package com.anush.hamrospace.notification.service.impl;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.notification.dto.request.DeviceTokenRegisterRequest;
import com.anush.hamrospace.notification.entity.DeviceToken;
import com.anush.hamrospace.notification.repository.DeviceTokenRepository;
import com.anush.hamrospace.notification.service.DeviceTokenService;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class DeviceTokenServiceImpl implements DeviceTokenService {

    private final DeviceTokenRepository deviceTokenRepository;
    private final UserRepository userRepository;

    @Override
    public void register(DeviceTokenRegisterRequest request) {
        if (request == null || request.token() == null || request.token().isBlank()) {
            throw new BadRequestException("Device token is required");
        }

        User user = resolveCurrentUserOrNull();
        String token = request.token().trim();
        String platform = normalizePlatform(request.platform());

        DeviceToken deviceToken = deviceTokenRepository.findByTokenAndDeletedAtIsNull(token)
                .orElseGet(DeviceToken::new);
        deviceToken.setUser(user); // null = anonymous/guest device; reassigned on login
        deviceToken.setToken(token);
        deviceToken.setPlatform(platform);
        deviceToken.setActive(true);
        deviceToken.setLastSeenAt(Instant.now());
        deviceToken.setDeletedAt(null);
        deviceTokenRepository.save(deviceToken);
    }

    @Override
    public void unregister(String token) {
        if (token == null || token.isBlank()) {
            throw new BadRequestException("Device token is required");
        }
        java.util.UUID currentUserId = resolveCurrentUserIdOrNull();
        DeviceToken deviceToken = deviceTokenRepository.findByTokenAndDeletedAtIsNull(token.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Device token not found"));
        if (currentUserId != null && deviceToken.getUser() != null
                && !currentUserId.equals(deviceToken.getUser().getId())) {
            throw new ResourceNotFoundException("Device token not found");
        }
        // Anonymous unregister is allowed by token possession (token is unguessable).
        deviceToken.setActive(false);
        deviceToken.setDeletedAt(Instant.now());
        deviceTokenRepository.save(deviceToken);
    }

    private User resolveCurrentUserOrNull() {
        try {
            var userId = SecurityUtil.getCurrentUserId();
            if (userId == null) {
                return null;
            }
            return userRepository.findByIdAndDeletedAtIsNull(userId).orElse(null);
        } catch (Exception ignored) {
            return null; // anonymous/guest
        }
    }

    private java.util.UUID resolveCurrentUserIdOrNull() {
        try {
            return SecurityUtil.getCurrentUserId();
        } catch (Exception ignored) {
            return null; // anonymous/guest
        }
    }

    private String normalizePlatform(String platform) {
        if (platform == null || platform.isBlank()) {
            return null;
        }
        String normalized = platform.trim().toUpperCase();
        return switch (normalized) {
            case "ANDROID", "IOS", "WEB" -> normalized;
            default -> "UNKNOWN";
        };
    }
}
