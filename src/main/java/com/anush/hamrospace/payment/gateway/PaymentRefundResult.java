package com.anush.hamrospace.payment.gateway;

public record PaymentRefundResult(
        boolean success,
        String status,
        String rawResponse,
        String failureReason
) {}
