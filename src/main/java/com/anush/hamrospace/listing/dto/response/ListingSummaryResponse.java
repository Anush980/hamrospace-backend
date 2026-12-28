package com.anush.hamrospace.listing.dto.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.PricingType;

public record ListingSummaryResponse(
        UUID id,
        String title,
        String slug,
        String tagline,
        BigDecimal rent,
        PricingType pricingType,
        BookingMode bookingMode,
        ListingPurpose purpose,
        ListingTypeSummaryResponse listingType,
        List<ResolvedSpecificationResponse> specifications,
        String address,
        String area,
        boolean verified,
        boolean available,
        BigDecimal averageRating,
        Integer reviewCount,
        String coverImageUrl,
        String rejectionReason,
        boolean active,
        boolean negotiable,
        String idempotencyKey) {

    public ListingSummaryResponse withMetadata(ListingTypeSummaryResponse newListingType,
            List<ResolvedSpecificationResponse> newSpecifications) {
        return new ListingSummaryResponse(
                id, title, slug, tagline, rent, pricingType, bookingMode, purpose, newListingType,
                newSpecifications, address, area, verified, available, averageRating, reviewCount,
                coverImageUrl, rejectionReason, active, negotiable, idempotencyKey);
    }
}
