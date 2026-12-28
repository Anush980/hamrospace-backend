package com.anush.hamrospace.listing.dto.response;

import java.util.UUID;

public record ListingTypeSpecificationResponse(
        UUID id,
        UUID listingTypeId,
        UUID specificationId,
        String specificationCode,
        String specificationName,
        boolean required,
        boolean highlight,
        int displayOrder) {
}
