package com.anush.hamrospace.payment.controller;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.common.dto.response.ApiResponse;
import com.anush.hamrospace.core.config.AppProperties;
import com.anush.hamrospace.payment.config.KhaltiProperties;
import com.anush.hamrospace.payment.dto.response.PaymentVerificationResponse;
import com.anush.hamrospace.payment.service.PaymentService;

import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPath.VERSION + ApiPath.PAYMENT)
public class PaymentController {

    private final PaymentService paymentService;
    private final AppProperties appProperties;
    private final KhaltiProperties khaltiProperties;

    @GetMapping("/config")
    @Operation(summary = "Get enabled payment gateways configuration")
    public ApiResponse<Map<String, Boolean>> getPaymentConfig() {
        return ApiResponse.ok("Payment config fetched", Map.of("khaltiEnabled", khaltiProperties.isEnabled()));
    }

    @PostMapping("/{id}/verify")
    @Operation(summary = "Verify a payment with the payment gateway")
    public ApiResponse<PaymentVerificationResponse> verifyPayment(@PathVariable("id") UUID paymentId) {
        return ApiResponse.ok("Payment verification completed", paymentService.verifyPayment(paymentId));
    }

    @GetMapping("/khalti/callback")
    @Operation(summary = "Khalti payment callback")
    public ResponseEntity<Void> khaltiCallback(
            @RequestParam(name = "pidx", required = false) String pidx,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "purchase_order_id", required = false) String purchaseOrderId) {
        String redirectBase = appProperties.getFrontendUrl() + "/payments/result";
        try {
            PaymentVerificationResponse response = paymentService.handleKhaltiCallback(pidx);
            URI redirectUri = org.springframework.web.util.UriComponentsBuilder.fromUriString(redirectBase)
                    .queryParam("paymentId", response.paymentId())
                    .queryParam("bookingId", response.bookingId())
                    .queryParam("status", response.status().name())
                    .encode()
                    .build()
                    .toUri();
            return ResponseEntity.status(HttpStatus.FOUND).location(redirectUri).build();
        } catch (Exception ex) {
            log.warn("Khalti callback verification failed for pidx={}", pidx, ex);
            org.springframework.web.util.UriComponentsBuilder builder =
                    org.springframework.web.util.UriComponentsBuilder.fromUriString(redirectBase)
                            .queryParam("status", "FAILED");
            if (pidx != null) {
                builder.queryParam("pidx", pidx);
            }
            if (purchaseOrderId != null) {
                builder.queryParam("purchaseOrderId", purchaseOrderId);
            }
            return ResponseEntity.status(HttpStatus.FOUND).location(builder.encode().build().toUri()).build();
        }
    }
}
