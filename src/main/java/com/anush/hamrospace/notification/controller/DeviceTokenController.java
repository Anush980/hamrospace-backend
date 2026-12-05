package com.anush.hamrospace.notification.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.notification.dto.request.DeviceTokenRegisterRequest;
import com.anush.hamrospace.notification.service.DeviceTokenService;

import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.NOTIFICATION + "/devices")
public class DeviceTokenController {

    private final DeviceTokenService deviceTokenService;

    @PostMapping
    @Operation(summary = "Register a device push token for the current user")
    public ApiResponse<Void> register(@Valid @RequestBody DeviceTokenRegisterRequest request) {
        deviceTokenService.register(request);
        return ApiResponse.ok("Device token registered successfully");
    }

    @DeleteMapping
    @Operation(summary = "Unregister a device push token for the current user")
    public ApiResponse<Void> unregister(@RequestParam("token") String token) {
        deviceTokenService.unregister(token);
        return ApiResponse.ok("Device token unregistered successfully");
    }
}
