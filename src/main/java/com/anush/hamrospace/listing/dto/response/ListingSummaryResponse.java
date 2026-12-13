package com.anush.hamrospace.listing.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.enums.PropertyType;
import com.anush.hamrospace.listing.enums.RoomType;

public record ListingSummaryResponse(
    UUID id,
    String title,
    String slug,
    String tagline,
    BigDecimal rent,
    PricingType pricingType,
    BookingMode bookingMode,
    String address,
    String area,
    PropertyType propertyType,
    RoomType roomType,
    boolean verified,
    boolean available,
    BigDecimal averageRating,
    Integer reviewCount,
    String coverImageUrl,
    String rejectionReason,
    boolean active,
    boolean negotiable
) {

    public ListingSummaryResponse(UUID id, String title, String slug, String tagline, BigDecimal rent,
            PricingType pricingType, BookingMode bookingMode, String address, String area,
            PropertyType propertyType, RoomType roomType, boolean verified, boolean available,
            BigDecimal averageRating, Integer reviewCount, String coverImageUrl, String rejectionReason,
            boolean active) {
        this(id, title, slug, tagline, rent, pricingType, bookingMode, address, area, propertyType, roomType,
                verified, available, averageRating, reviewCount, coverImageUrl, rejectionReason, active, false);
    }

    public ListingSummaryResponse(UUID id, String title, String slug, String tagline, BigDecimal rent,
            PricingType pricingType, String address, PropertyType propertyType, RoomType roomType,
            boolean verified, boolean available, BigDecimal averageRating, Integer reviewCount,
            String coverImageUrl, String rejectionReason) {
        this(id, title, slug, tagline, rent, pricingType, null, address, null, propertyType, roomType, verified,
                available, averageRating, reviewCount, coverImageUrl, rejectionReason, true, false);
    }
}
