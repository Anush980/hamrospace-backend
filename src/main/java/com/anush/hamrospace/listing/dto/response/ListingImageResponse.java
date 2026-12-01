package com.anush.hamrospace.listing.dto.response;

import java.util.List;
import java.util.UUID;

public record ListingImageResponse(
        String coverImageUrl,
        List<ListingImageDto> listingImages
) {
    public record ListingImageDto(
            UUID id,
            String objectKey,
            String publicUrl,
            String altText,
            Integer displayOrder
    ) {}
}