package com.anush.hamrospace.notification.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.notification.dto.response.NotificationResponse;
import com.anush.hamrospace.notification.dto.response.UnreadCountResponse;
import com.anush.hamrospace.notification.enums.NotificationCategory;
import com.anush.hamrospace.notification.service.NotificationService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.NOTIFICATION)
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    @Operation(summary = "Get my notifications")
    public ApiResponse<PageResponse<NotificationResponse>> getMyNotifications(
            @RequestParam(name = "category", required = false) NotificationCategory category,
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Notifications fetched successfully",
                notificationService.getMyNotifications(category, paginationRequest));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Get unread notification count")
    public ApiResponse<UnreadCountResponse> getUnreadCount() {
        return ApiResponse.ok("Unread count fetched successfully", notificationService.getUnreadCount());
    }

    @PatchMapping("/{id}/read")
    @Operation(summary = "Mark a notification as read")
    public ApiResponse<Void> markAsRead(@PathVariable("id") UUID notificationId) {
        notificationService.markAsRead(notificationId);
        return ApiResponse.ok("Notification marked as read");
    }

    @PatchMapping("/read-all")
    @Operation(summary = "Mark all notifications as read")
    public ApiResponse<Void> markAllAsRead() {
        notificationService.markAllAsRead();
        return ApiResponse.ok("Notifications marked as read");
    }

    @GetMapping("/public")
    @Operation(summary = "Get public promotional/announcement notifications (no auth)")
    public ApiResponse<PageResponse<NotificationResponse>> getPublic(
            @Valid PaginationRequest paginationRequest) {
        return ApiResponse.ok("Public notifications fetched successfully",
                notificationService.getPublicNotifications(paginationRequest));
    }
}
