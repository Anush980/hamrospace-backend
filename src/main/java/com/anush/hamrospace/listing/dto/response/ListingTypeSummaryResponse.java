package com.anush.hamrospace.listing.dto.response;

import java.util.Set;
import java.util.UUID;

import com.anush.hamrospace.listing.enums.ListingPurpose;

public record ListingTypeSummaryResponse(
        UUID id,
        String code,
        String name,
        String icon,
        Set<ListingPurpose> allowedPurposes) {
}
