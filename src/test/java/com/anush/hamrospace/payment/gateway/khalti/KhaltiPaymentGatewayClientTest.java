package com.anush.hamrospace.payment.gateway.khalti;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.payment.config.KhaltiProperties;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.enums.PaymentPurpose;
import com.anush.hamrospace.payment.gateway.PaymentInitiationCommand;
import com.anush.hamrospace.payment.gateway.PaymentInitiationResult;
import com.anush.hamrospace.payment.gateway.PaymentVerificationCommand;
import com.anush.hamrospace.payment.gateway.PaymentVerificationResult;
import com.fasterxml.jackson.databind.ObjectMapper;

class KhaltiPaymentGatewayClientTest {

    private MockRestServiceServer server;
    private KhaltiPaymentGatewayClient client;

    @BeforeEach
    void setUp() {
        KhaltiProperties properties = new KhaltiProperties();
        properties.setEnabled(true);
        properties.setSecretKey("test_secret");
        properties.setInitiateUrl("https://khalti.test/initiate/");
        properties.setLookupUrl("https://khalti.test/lookup/");
        properties.setReturnUrl("http://localhost:3000/payments/khalti/callback");
        properties.setWebsiteUrl("http://localhost:3000");

        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = new KhaltiPaymentGatewayClient(properties, new ObjectMapper(), builder);
    }

    @Test
    void initiateReturnsPidxAndPaymentUrl() {
        server.expect(requestTo("https://khalti.test/initiate/"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Key test_secret"))
                .andRespond(withSuccess(
                        "{\"pidx\":\"pidx_123\",\"payment_url\":\"https://pay.khalti.test/123\",\"expires_at\":\"2026-12-01T00:00:00Z\"}",
                        MediaType.APPLICATION_JSON));

        PaymentInitiationResult result = client.initiate(new PaymentInitiationCommand(
                java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), PaymentGatewayType.KHALTI,
                PaymentPurpose.BOOKING_FEE, new BigDecimal("50.00"), "NPR",
                "booking-1", "Booking fee", "Guest", "guest@example.com"));

        assertThat(result.gatewayTransactionId()).isEqualTo("pidx_123");
        assertThat(result.redirectUrl()).isEqualTo("https://pay.khalti.test/123");
        server.verify();
    }

    @Test
    void verifyReturnsSuccessWhenCompleted() {
        server.expect(requestTo("https://khalti.test/lookup/"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess(
                        "{\"pidx\":\"pidx_123\",\"total_amount\":5000,\"status\":\"Completed\",\"transaction_id\":\"txn_123\"}",
                        MediaType.APPLICATION_JSON));

        PaymentVerificationResult result = client.verify(new PaymentVerificationCommand("pidx_123"));

        assertThat(result.success()).isTrue();
        assertThat(result.gatewayReference()).isEqualTo("txn_123");
        assertThat(result.amount()).isEqualByComparingTo("50.00");
        server.verify();
    }

    @Test
    void verifyReturnsFailureWhenNotCompleted() {
        server.expect(requestTo("https://khalti.test/lookup/"))
                .andRespond(withSuccess(
                        "{\"pidx\":\"pidx_123\",\"total_amount\":5000,\"status\":\"Pending\"}",
                        MediaType.APPLICATION_JSON));

        PaymentVerificationResult result = client.verify(new PaymentVerificationCommand("pidx_123"));

        assertThat(result.success()).isFalse();
        assertThat(result.status()).isEqualTo("Pending");
        server.verify();
    }

    @Test
    void initiateThrowsWhenDisabled() {
        KhaltiProperties properties = new KhaltiProperties();
        properties.setEnabled(false);
        RestClient.Builder builder = RestClient.builder();
        KhaltiPaymentGatewayClient disabledClient = new KhaltiPaymentGatewayClient(properties, new ObjectMapper(), builder);

        assertThatThrownBy(() -> disabledClient.initiate(new PaymentInitiationCommand(
                java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), PaymentGatewayType.KHALTI,
                PaymentPurpose.BOOKING_FEE, new BigDecimal("50.00"), "NPR",
                "booking-1", "Booking fee", "Guest", "guest@example.com")))
                .isInstanceOf(com.anush.hamrospace.core.exception.http.BadRequestException.class);
    }
}
