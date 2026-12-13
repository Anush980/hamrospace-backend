package com.anush.hamrospace.notification.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.notification.enums.NotificationRecurrence;
import com.anush.hamrospace.notification.enums.NotificationStatus;
import com.anush.hamrospace.notification.enums.NotificationType;

public record AdminBroadcastResponse(
        UUID broadcastId,
        NotificationType type,
        String title,
        String message,
        NotificationStatus status,
        NotificationRecurrence recurrence,
        long recipientCount,
        Instant scheduledAt,
        Instant sentAt,
        Instant createdAt
) {
}
