package com.anush.hamrospace.release.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AppReleasePresignRequest(
        @NotBlank String fileName,
        @NotNull @Min(1) Long size) {
}
