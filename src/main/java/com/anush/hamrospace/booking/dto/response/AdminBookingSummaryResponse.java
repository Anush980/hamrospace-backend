package com.anush.hamrospace.booking.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.common.enums.PaymentMethod;

public record AdminBookingSummaryResponse(
        UUID id,
        UUID listingId,
        String listingTitle,
        String guestName,
        String guestEmail,
        String hostName,
        String hostPhone,
        BigDecimal totalPrice,
        BigDecimal bookingFeeAmount,
        BookingStatus status,
        BookingFeeStatus bookingFeeStatus,
        PaymentMethod paymentMethod,
        Instant moveInDate,
        Instant createdAt) {
}
