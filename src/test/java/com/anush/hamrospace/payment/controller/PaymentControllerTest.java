package com.anush.hamrospace.payment.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.core.config.AppProperties;
import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;
import com.anush.hamrospace.payment.dto.response.PaymentVerificationResponse;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.enums.PaymentPurpose;
import com.anush.hamrospace.payment.enums.PaymentTransactionStatus;
import com.anush.hamrospace.payment.service.PaymentService;

class PaymentControllerTest {

    private static final UUID PAYMENT_ID = UUID.randomUUID();
    private static final UUID BOOKING_ID = UUID.randomUUID();

    private PaymentService paymentService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        paymentService = mock(PaymentService.class);
        AppProperties appProperties = mock(AppProperties.class);
        when(appProperties.getFrontendUrl()).thenReturn("http://localhost:3000");
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new PaymentController(paymentService, appProperties,
                                new com.anush.hamrospace.payment.config.KhaltiProperties()))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void verifyPaymentDelegatesAndReturnsResponse() throws Exception {
        PaymentVerificationResponse response = verifiedResponse();
        when(paymentService.verifyPayment(PAYMENT_ID)).thenReturn(response);

        mockMvc.perform(post("/v1/payments/{id}/verify", PAYMENT_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.bookingFeeStatus").value("PAID"));

        verify(paymentService).verifyPayment(PAYMENT_ID);
    }

    @Test
    void khaltiCallbackRedirectsToFrontendWithStatus() throws Exception {
        when(paymentService.handleKhaltiCallback("pidx_123")).thenReturn(verifiedResponse());

        mockMvc.perform(get("/v1/payments/khalti/callback").param("pidx", "pidx_123"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.containsString("/payments/result")))
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.containsString("status=SUCCESS")));

        verify(paymentService).handleKhaltiCallback("pidx_123");
    }

    @Test
    void khaltiCallbackRedirectsToFailureOnError() throws Exception {
        when(paymentService.handleKhaltiCallback("pidx_bad")).thenThrow(new RuntimeException("boom"));

        mockMvc.perform(get("/v1/payments/khalti/callback").param("pidx", "pidx_bad"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.containsString("status=FAILED")));
    }

    @Test
    void khaltiCallbackWithBlankPidxRedirectsToFailureInsteadOf415() throws Exception {
        when(paymentService.handleKhaltiCallback("   ")).thenThrow(new RuntimeException("blank pidx"));

        mockMvc.perform(get("/v1/payments/khalti/callback").param("pidx", "   "))
                .andExpect(status().isFound())
                .andExpect(header().string("Location",
                        org.hamcrest.Matchers.containsString("status=FAILED")));
    }

    private static PaymentVerificationResponse verifiedResponse() {
        return new PaymentVerificationResponse(
                PAYMENT_ID, BOOKING_ID, PaymentGatewayType.KHALTI, PaymentPurpose.BOOKING_FEE,
                PaymentTransactionStatus.SUCCESS, BookingFeeStatus.PAID,
                new BigDecimal("50.00"), "NPR", "txn_123", Instant.now(), "Payment verified successfully");
    }
}
