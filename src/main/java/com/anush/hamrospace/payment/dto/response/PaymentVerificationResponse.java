package com.anush.hamrospace.payment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.enums.PaymentPurpose;
import com.anush.hamrospace.payment.enums.PaymentTransactionStatus;

public record PaymentVerificationResponse(
        UUID paymentId,
        UUID bookingId,
        PaymentGatewayType gateway,
        PaymentPurpose purpose,
        PaymentTransactionStatus status,
        BookingStatus bookingStatus,
        BookingFeeStatus bookingFeeStatus,
        BigDecimal amount,
        String currency,
        String gatewayReference,
        Instant paidAt,
        String message) {

    public PaymentVerificationResponse(
            UUID paymentId, UUID bookingId, PaymentGatewayType gateway, PaymentPurpose purpose,
            PaymentTransactionStatus status, BookingFeeStatus bookingFeeStatus, BigDecimal amount,
            String currency, String gatewayReference, Instant paidAt, String message) {
        this(paymentId, bookingId, gateway, purpose, status, null, bookingFeeStatus, amount, currency,
                gatewayReference, paidAt, message);
    }
}
