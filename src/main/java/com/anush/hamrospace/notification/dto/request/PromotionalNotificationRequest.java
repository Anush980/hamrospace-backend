package com.anush.hamrospace.notification.dto.request;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.notification.enums.NotificationRecurrence;
import com.anush.hamrospace.notification.enums.NotificationType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PromotionalNotificationRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 150, message = "Title must be at most 150 characters")
        String title,

        @NotBlank(message = "Message is required")
        @Size(max = 1000, message = "Message must be at most 1000 characters")
        String message,

        @NotNull(message = "Notification type is required")
        NotificationType type,

        @NotNull(message = "Audience is required")
        Audience audience,

        UUID recipientId,

        Instant scheduledAt,

        NotificationRecurrence recurrence
) {

    public PromotionalNotificationRequest(
            String title,
            String message,
            NotificationType type,
            Audience audience,
            UUID recipientId,
            Instant scheduledAt) {
        this(title, message, type, audience, recipientId, scheduledAt, null);
    }

    public enum Audience {
        ALL_USERS,
        SINGLE_USER
    }
}
