package com.anush.hamrospace.homeservice.dto.request;

import jakarta.validation.constraints.NotBlank;

public record ConfirmHomeServiceImageRequest(@NotBlank String objectKey) {
}
