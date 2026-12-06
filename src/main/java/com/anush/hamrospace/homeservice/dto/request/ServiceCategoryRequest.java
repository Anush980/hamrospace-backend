package com.anush.hamrospace.homeservice.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ServiceCategoryRequest(
                @NotBlank @Size(max = 100) String name,
                @Size(max = 80) String iconKey,
                @Size(max = 255) String description,
                Boolean active) {
}
