package com.anush.hamrospace.payment.gateway;

import java.math.BigDecimal;
import java.util.UUID;

import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.enums.PaymentPurpose;

public record PaymentInitiationCommand(
        UUID paymentId,
        UUID bookingId,
        PaymentGatewayType gateway,
        PaymentPurpose purpose,
        BigDecimal amount,
        String currency,
        String purchaseOrderId,
        String purchaseOrderName,
        String customerName,
        String customerEmail) {
}
