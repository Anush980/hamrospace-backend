package com.anush.hamrospace.notification.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.notification.dto.request.PromotionalNotificationRequest;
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
}
