package com.anush.hamrospace.booking.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.common.enums.PaymentMethod;
import com.anush.hamrospace.listing.enums.PricingType;

public record BookingSummaryResponse(
    UUID id,

    UUID listingId,
    String listingTitle,
    String listingSlug,
    PricingType pricingType,

    BigDecimal totalPrice,
    BigDecimal monthlyRent,
    BigDecimal bookingFeeAmount,
    BigDecimal amountDueAtCheckIn,

    Instant moveInDate,
    Integer numberOfNights,
    BookingStatus status,
    BookingFeeStatus bookingFeeStatus,
    Instant bookingFeePaidAt,
    PaymentMethod paymentMethod,

    Instant checkedInAt,
    Instant createdAt,
    BigDecimal offeredPrice,
    BigDecimal counterPrice,
    boolean listingNegotiable
) {

    public BookingSummaryResponse(
            UUID id, UUID listingId, String listingTitle, String listingSlug,
            BigDecimal monthlyRent, BigDecimal bookingFeeAmount, Instant moveInDate,
            BookingStatus status, BookingFeeStatus bookingFeeStatus, PaymentMethod paymentMethod,
            Instant checkedInAt, Instant createdAt) {
        this(id, listingId, listingTitle, listingSlug, null, null, monthlyRent, bookingFeeAmount, null,
                moveInDate, null, status, bookingFeeStatus, null, paymentMethod, checkedInAt, createdAt, null, null, false);
    }
}
