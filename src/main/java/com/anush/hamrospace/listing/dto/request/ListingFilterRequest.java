package com.anush.hamrospace.listing.dto.request;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;

public record ListingFilterRequest(
        String keyword,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        @Min(value = -90, message = "latitude must be between -90 and 90")
        @Max(value = 90, message = "latitude must be between -90 and 90") Double latitude,
        @Min(value = -180, message = "longitude must be between -180 and 180")
        @Max(value = 180, message = "longitude must be between -180 and 180") Double longitude,
        @Positive(message = "radiusKm must be greater than 0")
        @Max(value = 100, message = "radiusKm must not exceed 100") Double radiusKm,
        UUID listingTypeId,
        ListingPurpose purpose,
        BookingMode bookingMode,
        String area,
        Boolean verifiedOnly,
        List<UUID> amenityIds) {

    @JsonIgnore
    @AssertTrue(message = "latitude and longitude must be provided together; radiusKm requires both")
    public boolean isRadiusComplete() {
        boolean hasLatitude = latitude != null;
        boolean hasLongitude = longitude != null;
        boolean hasRadius = radiusKm != null;

        if (hasLatitude != hasLongitude) {
            return false;
        }
        return !hasRadius || hasLatitude;
    }

    @JsonIgnore
    public ListingFilterRequest withRadiusKm(Double newRadiusKm) {
        return new ListingFilterRequest(
                keyword,
                minPrice,
                maxPrice,
                latitude,
                longitude,
                newRadiusKm,
                listingTypeId,
                purpose,
                bookingMode,
                area,
                verifiedOnly,
                amenityIds);
    }
}
