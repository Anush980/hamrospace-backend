package com.anush.hamrospace.payment.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.enums.PaymentPurpose;
import com.anush.hamrospace.payment.enums.PaymentTransactionStatus;

public record PaymentInitiateResponse(
        UUID paymentId,
        UUID bookingId,
        PaymentGatewayType gateway,
        PaymentPurpose purpose,
        PaymentTransactionStatus status,
        BigDecimal amount,
        String currency,
        String redirectUrl,
        Instant expiresAt) {
}
