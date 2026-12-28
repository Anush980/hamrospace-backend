package com.anush.hamrospace.listing.dto.response;

import java.util.List;

import com.anush.hamrospace.amenity.dto.response.AmenityResponse;

public record ListingFormConfigResponse(
        ListingTypeSummaryResponse listingType,
        List<FormSpecificationResponse> specifications,
        List<AmenityResponse> amenities) {
}
