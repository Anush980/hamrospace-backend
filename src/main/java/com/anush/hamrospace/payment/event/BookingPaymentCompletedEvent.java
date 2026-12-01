package com.anush.hamrospace.payment.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.payment.enums.PaymentGatewayType;

public record BookingPaymentCompletedEvent(
        UUID paymentId,
        UUID bookingId,
        UUID guestUserId,
        String guestEmail,
        String guestName,
        String listingTitle,
        Instant moveInDate,
        BigDecimal amount,
        String currency,
        PaymentGatewayType gateway,
        String gatewayReference,
        Instant paidAt) {
}
