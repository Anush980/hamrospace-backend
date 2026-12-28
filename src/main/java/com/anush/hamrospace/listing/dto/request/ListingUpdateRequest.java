package com.anush.hamrospace.listing.dto.request;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.anush.hamrospace.common.dto.request.ContactInfoRequest;
import com.anush.hamrospace.core.config.jackson.LenientInstantDeserializer;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.PricingType;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record ListingUpdateRequest(

        @Size(max = 255, message = "Title must not exceed 255 characters") String title,

        String description,

        @Size(max = 150, message = "Tagline must not exceed 150 characters") String tagline,

        @DecimalMin(value = "0.0", inclusive = false, message = "Rent must be greater than zero") BigDecimal rent,

        BigDecimal deposit,

        String address,

        @Size(max = 150, message = "Area must not exceed 150 characters") String area,

        Double latitude,

        Double longitude,

        PricingType pricingType,

        BookingMode bookingMode,

        Boolean negotiable,

        Boolean available,

        UUID listingTypeId,

        ListingPurpose purpose,

        Map<String, Object> specifications,

        @JsonDeserialize(using = LenientInstantDeserializer.class) Instant availableFrom,

        @Min(value = 0, message = "Minimum stay months must be 0 or greater") Integer minStayMonths,

        List<String> houseRules,

        Boolean isThirdPartyListing,

        @Valid ContactInfoRequest contactInfo,

        Set<UUID> amenityIds) {
}
