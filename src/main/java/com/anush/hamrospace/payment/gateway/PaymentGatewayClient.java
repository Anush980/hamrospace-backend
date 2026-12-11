package com.anush.hamrospace.payment.gateway;

import com.anush.hamrospace.payment.enums.PaymentGatewayType;

public interface PaymentGatewayClient {

    PaymentGatewayType type();

    PaymentInitiationResult initiate(PaymentInitiationCommand command);

    PaymentVerificationResult verify(PaymentVerificationCommand command);

    default PaymentRefundResult refund(PaymentRefundCommand command) {
        throw new UnsupportedOperationException("Refund not supported for this gateway");
    }
}
