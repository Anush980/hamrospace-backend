package com.anush.hamrospace.notification.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DeviceTokenRegisterRequest(
        @NotBlank(message = "Token is required")
        @Size(max = 512, message = "Token is too long")
        String token,

        @Size(max = 30, message = "Platform is too long")
        String platform
) {
}
