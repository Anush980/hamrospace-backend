package com.anush.hamrospace.listing.dto.request;

import java.util.List;

import com.anush.hamrospace.listing.enums.SpecInputType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SpecificationRequest(
        @NotBlank(message = "Code is required") @Size(max = 50) String code,
        @NotBlank(message = "Name is required") @Size(max = 120) String name,
        @Size(max = 255) String icon,
        @NotNull(message = "Input type is required") SpecInputType inputType,
        @Size(max = 50) String unit,
        List<@Size(max = 120) String> options,
        Boolean active) {
}
