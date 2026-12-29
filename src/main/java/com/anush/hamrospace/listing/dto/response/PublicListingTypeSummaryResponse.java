package com.anush.hamrospace.listing.dto.response;

import java.util.UUID;

public record PublicListingTypeSummaryResponse(
        UUID id,
        String code,
        String name,
        String icon) {
}
