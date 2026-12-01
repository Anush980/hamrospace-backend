package com.anush.hamrospace.payment.dto.request;

import com.anush.hamrospace.payment.enums.PaymentGatewayType;

import jakarta.validation.constraints.NotNull;

public record PaymentInitiateRequest(
        @NotNull(message = "Payment gateway is required")
        PaymentGatewayType gateway) {
}
