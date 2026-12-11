package com.anush.hamrospace.payment.gateway;

import java.math.BigDecimal;

public record PaymentRefundCommand(
        String gatewayTransactionId,
        String gatewayReference,
        BigDecimal amount
) {}
