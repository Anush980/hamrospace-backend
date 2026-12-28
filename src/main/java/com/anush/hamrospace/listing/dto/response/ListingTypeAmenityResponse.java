package com.anush.hamrospace.listing.dto.response;

import java.util.UUID;

public record ListingTypeAmenityResponse(
        UUID id,
        UUID listingTypeId,
        UUID amenityId,
        String amenityName,
        int displayOrder) {
}
