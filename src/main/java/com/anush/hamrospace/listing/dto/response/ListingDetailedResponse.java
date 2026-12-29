package com.anush.hamrospace.listing.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonInclude;

import com.anush.hamrospace.amenity.dto.response.AmenityResponse;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ListingDetailedResponse(
        UUID id,
        String title,
        String slug,
        String description,
        String tagline,
        BigDecimal rent,
        BigDecimal deposit,
        String address,
        String area,
        Double latitude,
        Double longitude,
        ListingStatus status,
        PricingType pricingType,
        BookingMode bookingMode,
        ListingPurpose purpose,
        ListingTypeSummaryResponse listingType,
        List<ResolvedSpecificationResponse> specifications,
        boolean verified,
        Instant availableFrom,
        Integer minStayMonths,
        boolean available,
        BigDecimal averageRating,
        Integer reviewCount,
        List<String> houseRules,
        String coverImageUrl,
        List<ListingImageResponse.ListingImageDto> images,
        Set<AmenityResponse> amenities,
        HostResponse host,
        Instant createdAt,
        Instant updatedAt,
        String rejectionReason,
        boolean active,
        boolean negotiable,
        String idempotencyKey) {

    public ListingDetailedResponse withMetadata(ListingTypeSummaryResponse newListingType,
            List<ResolvedSpecificationResponse> newSpecifications) {
        return new ListingDetailedResponse(
                id, title, slug, description, tagline, rent, deposit, address, area, latitude, longitude,
                status, pricingType, bookingMode, purpose, newListingType, newSpecifications, verified,
                availableFrom, minStayMonths, available, averageRating, reviewCount, houseRules,
                coverImageUrl, images, amenities, host, createdAt, updatedAt, rejectionReason, active, negotiable, idempotencyKey);
    }

    public ListingDetailedResponse withCoordinates(Double newLatitude, Double newLongitude) {
        return new ListingDetailedResponse(
                id, title, slug, description, tagline, rent, deposit, address, area,
                newLatitude, newLongitude, status, pricingType, bookingMode, purpose, listingType,
                specifications, verified, availableFrom, minStayMonths, available, averageRating,
                reviewCount, houseRules, coverImageUrl, images, amenities, host, createdAt, updatedAt,
                rejectionReason, active, negotiable, idempotencyKey);
    }

    /** Hide owner/admin-only fields from public detail responses. */
    public ListingDetailedResponse withoutPrivateFields() {
        return new ListingDetailedResponse(
                id, title, slug, description, tagline, rent, deposit, address, area, latitude, longitude,
                status, pricingType, bookingMode, purpose, listingType, specifications, verified,
                availableFrom, minStayMonths, available, averageRating, reviewCount, houseRules,
                coverImageUrl, images, amenities, host, createdAt, updatedAt, null, active, negotiable, null);
    }
}
