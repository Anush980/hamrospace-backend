package com.anush.hamrospace.notification.event;

import java.util.UUID;

import com.anush.hamrospace.notification.enums.NotificationType;

public record BookingNotificationEvent(
        UUID recipientId,
        NotificationType type,
        String title,
        String message,
        UUID bookingId) {
}
