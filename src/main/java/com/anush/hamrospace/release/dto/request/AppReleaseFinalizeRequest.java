package com.anush.hamrospace.release.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AppReleaseFinalizeRequest(
        @NotBlank String objectKey,
        @Size(max = 4000) String releaseNotes) {
}
