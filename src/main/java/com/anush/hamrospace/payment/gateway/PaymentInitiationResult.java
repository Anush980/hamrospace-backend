package com.anush.hamrospace.payment.gateway;

import java.time.Instant;

public record PaymentInitiationResult(
        String gatewayTransactionId,
        String redirectUrl,
        Instant expiresAt,
        String rawResponse) {
}
