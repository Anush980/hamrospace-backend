package com.anush.hamrospace.payment.gateway;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;

@Component
public class PaymentGatewayRegistry {

    private final Map<PaymentGatewayType, PaymentGatewayClient> clients;

    public PaymentGatewayRegistry(List<PaymentGatewayClient> clients) {
        this.clients = clients.stream()
                .collect(Collectors.toUnmodifiableMap(PaymentGatewayClient::type, Function.identity()));
    }

    public PaymentGatewayClient get(PaymentGatewayType type) {
        PaymentGatewayClient client = clients.get(type);
        if (client == null) {
            throw new BadRequestException("Payment gateway is not supported: " + type);
        }
        return client;
    }
}
