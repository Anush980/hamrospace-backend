package com.anush.hamrospace.payment.gateway;

public record PaymentVerificationCommand(
        String gatewayTransactionId) {
}
