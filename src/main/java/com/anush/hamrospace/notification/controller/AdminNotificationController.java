package com.anush.hamrospace.notification.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.notification.dto.request.PromotionalNotificationRequest;
import com.anush.hamrospace.notification.dto.response.AdminBroadcastResponse;
import com.anush.hamrospace.notification.enums.NotificationStatus;
import com.anush.hamrospace.notification.service.NotificationService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.ADMIN + ApiPath.NOTIFICATION)
public class AdminNotificationController {

    private final NotificationService notificationService;

    @PostMapping("/promotional")
    @Operation(summary = "Create or schedule a promotional notification")
    public ApiResponse<Integer> createPromotional(
            @Valid @RequestBody PromotionalNotificationRequest request) {
        int recipients = notificationService.createPromotional(request);
        return ApiResponse.ok("Promotional notification created successfully", recipients);
    }

    @GetMapping("/broadcasts")
    @Operation(summary = "List scheduled, ongoing/recurring, and sent promotional broadcasts")
    public ApiResponse<PageResponse<AdminBroadcastResponse>> getBroadcasts(
            @RequestParam(required = false) NotificationStatus status,
            PaginationRequest paginationRequest) {
        return ApiResponse.ok(
                "Broadcasts fetched successfully",
                notificationService.getAdminBroadcasts(status, paginationRequest));
    }

    @PatchMapping("/broadcasts/{broadcastId}/stop")
    @Operation(summary = "Stop/cancel a scheduled or recurring broadcast")
    public ApiResponse<Void> stopBroadcast(@PathVariable UUID broadcastId) {
        notificationService.stopBroadcast(broadcastId);
        return ApiResponse.ok("Broadcast stopped successfully", null);
    }
}
