package com.anush.hamrospace.listing.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.PricingType;

/**
 * Public card shape for search and recommendation lists.
 * Deliberately excludes private/owner fields and exact address.
 */
public record PublicListingSummaryResponse(
        UUID id,
        String title,
        String slug,
        BigDecimal rent,
        PricingType pricingType,
        String area,
        PublicListingTypeSummaryResponse listingType,
        ListingPurpose purpose,
        boolean verified,
        boolean available,
        BigDecimal averageRating,
        Integer reviewCount,
        String coverImageUrl,
        boolean negotiable,
        List<ResolvedSpecificationResponse> specifications) {
}
