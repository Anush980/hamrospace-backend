package com.anush.hamrospace.listing.dto.request;

import java.util.Set;

import com.anush.hamrospace.listing.enums.ListingPurpose;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record ListingTypeRequest(
        @NotBlank(message = "Code is required") @Size(max = 50) String code,
        @NotBlank(message = "Name is required") @Size(max = 120) String name,
        @Size(max = 255) String icon,
        @NotEmpty(message = "At least one allowed purpose is required") Set<ListingPurpose> allowedPurposes,
        Boolean active) {
}
