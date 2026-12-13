package com.anush.hamrospace.booking.dto.request;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.common.enums.PaymentMethod;
import com.anush.hamrospace.core.config.jackson.LenientInstantDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record BookingCreateRequest(

    @NotNull(message = "Listing ID is required")
    UUID listingId,

    @NotNull(message = "Move-in date is required")
    @Future(message = "Move-in date must be in the future")
    @JsonDeserialize(using = LenientInstantDeserializer.class)
    Instant moveInDate,

    @Min(value = 1, message = "At least 1 guest")
    Integer numberOfGuests,

    @Size(max = 500, message = "Notes must not exceed 500 characters")
    String notes,

    @Min(value = 1, message = "Number of nights must be at least 1")
    Integer numberOfNights,

    Boolean houseRulesAccepted,

    PaymentMethod paymentMethod,

    BigDecimal offeredPrice
) {

    public BookingCreateRequest(UUID listingId, Instant moveInDate, Integer numberOfGuests, String notes) {
        this(listingId, moveInDate, numberOfGuests, notes, null, null, null, null);
    }

    public BookingCreateRequest(UUID listingId, Instant moveInDate, Integer numberOfGuests, String notes,
            Integer numberOfNights, Boolean houseRulesAccepted) {
        this(listingId, moveInDate, numberOfGuests, notes, numberOfNights, houseRulesAccepted, null, null);
    }

    public BookingCreateRequest(UUID listingId, Instant moveInDate, Integer numberOfGuests, String notes,
            Integer numberOfNights, Boolean houseRulesAccepted, PaymentMethod paymentMethod) {
        this(listingId, moveInDate, numberOfGuests, notes, numberOfNights, houseRulesAccepted, paymentMethod, null);
    }
}
