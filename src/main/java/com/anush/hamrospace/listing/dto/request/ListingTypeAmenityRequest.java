package com.anush.hamrospace.listing.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ListingTypeAmenityRequest(
        @NotNull(message = "Listing type is required") UUID listingTypeId,
        @NotNull(message = "Amenity is required") UUID amenityId,
        @Min(value = 0, message = "Display order must not be negative") Integer displayOrder) {
}
