package com.anush.hamrospace.notification.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.notification.enums.NotificationCategory;
import com.anush.hamrospace.notification.enums.NotificationStatus;
import com.anush.hamrospace.notification.enums.NotificationType;

public record NotificationResponse(
        UUID id,
        NotificationCategory category,
        NotificationType type,
        String title,
        String message,
        String referenceType,
        UUID referenceId,
        boolean read,
        Instant readAt,
        Instant scheduledAt,
        Instant sentAt,
        NotificationStatus status,
        Instant createdAt
) {
}
