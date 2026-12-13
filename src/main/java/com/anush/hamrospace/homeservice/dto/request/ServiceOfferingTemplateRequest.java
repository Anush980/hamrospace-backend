package com.anush.hamrospace.homeservice.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ServiceOfferingTemplateRequest(
        @NotNull(message = "Category is required") UUID categoryId,
        @NotBlank(message = "Service name is required") @Size(max = 120) String name,
        Boolean active
) {}
