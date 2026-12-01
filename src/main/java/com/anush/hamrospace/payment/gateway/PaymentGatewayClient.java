package com.anush.hamrospace.payment.gateway;

import com.anush.hamrospace.payment.enums.PaymentGatewayType;

public interface PaymentGatewayClient {

    PaymentGatewayType type();

    PaymentInitiationResult initiate(PaymentInitiationCommand command);

    PaymentVerificationResult verify(PaymentVerificationCommand command);
}
