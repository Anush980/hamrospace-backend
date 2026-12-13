package com.anush.hamrospace.notification.service;

import java.util.UUID;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.notification.dto.request.PromotionalNotificationRequest;
import com.anush.hamrospace.notification.dto.response.AdminBroadcastResponse;
import com.anush.hamrospace.notification.dto.response.NotificationResponse;
import com.anush.hamrospace.notification.dto.response.UnreadCountResponse;
import com.anush.hamrospace.notification.enums.NotificationCategory;
import com.anush.hamrospace.notification.enums.NotificationStatus;
import com.anush.hamrospace.notification.enums.NotificationType;

public interface NotificationService {

    PageResponse<NotificationResponse> getMyNotifications(NotificationCategory category,
            PaginationRequest paginationRequest);

    UnreadCountResponse getUnreadCount();

    void markAsRead(UUID notificationId);

    void markAllAsRead();

    /**
     * Creates an immediate IMPORTANT notification for a single recipient.
     */
    void notifyUser(UUID recipientId, NotificationType type, String title, String message,
            String referenceType, UUID referenceId);

    /**
     * Creates/schedules a promotional notification for the requested audience.
     */
    int createPromotional(PromotionalNotificationRequest request);

    /**
     * Dispatches due scheduled notifications. Intended for the scheduler.
     */
    int dispatchDueNotifications();

    com.anush.hamrospace.common.dto.response.PageResponse<com.anush.hamrospace.notification.dto.response.NotificationResponse> getPublicNotifications(
            com.anush.hamrospace.common.pagination.PaginationRequest paginationRequest);

    PageResponse<AdminBroadcastResponse> getAdminBroadcasts(NotificationStatus status,
            PaginationRequest paginationRequest);

    void stopBroadcast(UUID broadcastId);
}
