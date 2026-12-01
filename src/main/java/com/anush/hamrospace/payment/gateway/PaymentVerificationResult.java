package com.anush.hamrospace.payment.gateway;

import java.math.BigDecimal;

public record PaymentVerificationResult(
        boolean success,
        String status,
        String gatewayReference,
        BigDecimal amount,
        String currency,
        String rawResponse,
        String failureReason) {
}
