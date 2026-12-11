package com.anush.hamrospace.payment.gateway.khalti;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.payment.config.KhaltiProperties;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.gateway.PaymentGatewayClient;
import com.anush.hamrospace.payment.gateway.PaymentInitiationCommand;
import com.anush.hamrospace.payment.gateway.PaymentInitiationResult;
import com.anush.hamrospace.payment.gateway.PaymentVerificationCommand;
import com.anush.hamrospace.payment.gateway.PaymentVerificationResult;
import com.anush.hamrospace.payment.gateway.khalti.dto.KhaltiInitiateRequest;
import com.anush.hamrospace.payment.gateway.khalti.dto.KhaltiInitiateResponse;
import com.anush.hamrospace.payment.gateway.khalti.dto.KhaltiLookupRequest;
import com.anush.hamrospace.payment.gateway.khalti.dto.KhaltiLookupResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
public class KhaltiPaymentGatewayClient implements PaymentGatewayClient {

    private final KhaltiProperties properties;
    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public KhaltiPaymentGatewayClient(KhaltiProperties properties, ObjectMapper objectMapper,
            RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = restClientBuilder.build();
    }

    @Override
    public PaymentGatewayType type() {
        return PaymentGatewayType.KHALTI;
    }

    @Override
    public PaymentInitiationResult initiate(PaymentInitiationCommand command) {
        ensureEnabled();
        long amountPaisa = toPaisa(command.amount());

        Map<String, String> customerInfo = new HashMap<>();
        if (command.customerName() != null && !command.customerName().isBlank()) {
            customerInfo.put("name", command.customerName());
        }
        if (command.customerEmail() != null && !command.customerEmail().isBlank()) {
            customerInfo.put("email", command.customerEmail());
        }

        KhaltiInitiateRequest request = new KhaltiInitiateRequest(
                properties.getReturnUrl(),
                properties.getWebsiteUrl(),
                amountPaisa,
                command.purchaseOrderId(),
                command.purchaseOrderName(),
                customerInfo.isEmpty() ? null : customerInfo);

        try {
            KhaltiInitiateResponse response = restClient.post()
                    .uri(properties.getInitiateUrl())
                    .header("Authorization", "Key " + properties.getSecretKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(KhaltiInitiateResponse.class);

            if (response == null || response.pidx() == null || response.paymentUrl() == null) {
                throw new ConflictException("Khalti initiate returned an invalid response");
            }

            Instant expiresAt = parseInstant(response.expiresAt());
            return new PaymentInitiationResult(response.pidx(), response.paymentUrl(), expiresAt, toJson(response));
        } catch (RestClientResponseException ex) {
            log.warn("Khalti initiate failed: status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new ConflictException("Unable to initiate Khalti payment");
        } catch (ConflictException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Khalti initiate failed", ex);
            throw new ConflictException("Unable to initiate Khalti payment");
        }
    }

    @Override
    public PaymentVerificationResult verify(PaymentVerificationCommand command) {
        ensureEnabled();
        if (command.gatewayTransactionId() == null || command.gatewayTransactionId().isBlank()) {
            throw new BadRequestException("Gateway transaction id is required for verification");
        }

        try {
            KhaltiLookupResponse response = restClient.post()
                    .uri(properties.getLookupUrl())
                    .header("Authorization", "Key " + properties.getSecretKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new KhaltiLookupRequest(command.gatewayTransactionId()))
                    .retrieve()
                    .body(KhaltiLookupResponse.class);

            if (response == null) {
                return new PaymentVerificationResult(false, "UNKNOWN", null, null, "NPR", null,
                        "Khalti lookup returned an empty response");
            }

            boolean success = "Completed".equalsIgnoreCase(response.status());
            BigDecimal amount = response.totalAmount() == null ? null
                    : BigDecimal.valueOf(response.totalAmount()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
            String failureReason = success ? null : "Khalti payment status: " + response.status();

            return new PaymentVerificationResult(success, response.status(), response.transactionId(), amount, "NPR",
                    toJson(response), failureReason);
        } catch (RestClientResponseException ex) {
            log.warn("Khalti lookup failed: status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            return new PaymentVerificationResult(false, "LOOKUP_FAILED", null, null, "NPR", null,
                    "Unable to verify Khalti payment");
        } catch (Exception ex) {
            log.warn("Khalti lookup failed", ex);
            return new PaymentVerificationResult(false, "LOOKUP_FAILED", null, null, "NPR", null,
                    "Unable to verify Khalti payment");
        }
    }

    @Override
    public com.anush.hamrospace.payment.gateway.PaymentRefundResult refund(com.anush.hamrospace.payment.gateway.PaymentRefundCommand command) {
        ensureEnabled();
        if (properties.getRefundUrl() == null || properties.getRefundUrl().isBlank()) {
            throw new ConflictException("Khalti refund is not configured (missing refund-url)");
        }
        String txnId = command.gatewayReference() != null && !command.gatewayReference().isBlank()
                ? command.gatewayReference()
                : command.gatewayTransactionId();
        if (txnId == null || txnId.isBlank()) {
            throw new BadRequestException("Khalti transaction id is required for refund");
        }
        long amountPaisa = toPaisa(command.amount());
        try {
            com.anush.hamrospace.payment.gateway.khalti.dto.KhaltiRefundResponse response = restClient.post()
                    .uri(properties.getRefundUrl())
                    .header("Authorization", "Key " + properties.getSecretKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new com.anush.hamrospace.payment.gateway.khalti.dto.KhaltiRefundRequest(txnId, amountPaisa))
                    .retrieve()
                    .body(com.anush.hamrospace.payment.gateway.khalti.dto.KhaltiRefundResponse.class);

            if (response == null) {
                return new com.anush.hamrospace.payment.gateway.PaymentRefundResult(false, "UNKNOWN", null, "Khalti refund returned empty response");
            }
            String status = response.status() == null ? "UNKNOWN" : response.status();
            boolean ok = "Completed".equalsIgnoreCase(status) || "Refunded".equalsIgnoreCase(status) || "Success".equalsIgnoreCase(status);
            return new com.anush.hamrospace.payment.gateway.PaymentRefundResult(ok, status, toJson(response), ok ? null : "Khalti refund status: " + status);
        } catch (RestClientResponseException ex) {
            log.warn("Khalti refund failed: status={} body={}", ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new ConflictException("Khalti refund failed: " + ex.getResponseBodyAsString());
        } catch (ConflictException | BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Khalti refund failed", ex);
            throw new ConflictException("Unable to process Khalti refund");
        }
    }

    private void ensureEnabled() {
        if (!properties.isEnabled()) {
            throw new BadRequestException("Khalti payment is not enabled");
        }
        if (properties.getSecretKey() == null || properties.getSecretKey().isBlank()) {
            throw new ConflictException("Khalti payment is not configured");
        }
        if (properties.getInitiateUrl() == null || properties.getInitiateUrl().isBlank()
                || properties.getLookupUrl() == null || properties.getLookupUrl().isBlank()
                || properties.getReturnUrl() == null || properties.getReturnUrl().isBlank()
                || properties.getWebsiteUrl() == null || properties.getWebsiteUrl().isBlank()) {
            throw new ConflictException("Khalti payment is not configured");
        }
    }

    private long toPaisa(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BadRequestException("Payment amount must be greater than zero");
        }
        BigDecimal paisa = amount.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.UNNECESSARY);
        return paisa.longValueExact();
    }

    private Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (Exception ex) {
            log.debug("Unable to parse Khalti expires_at: {}", value);
            return null;
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            log.debug("Unable to serialize Khalti response", ex);
            return null;
        }
    }
}
