package com.anush.hamrospace.payment.service;

import java.util.UUID;

import com.anush.hamrospace.payment.dto.request.PaymentInitiateRequest;
import com.anush.hamrospace.payment.dto.response.PaymentInitiateResponse;
import com.anush.hamrospace.payment.dto.response.PaymentVerificationResponse;

public interface PaymentService {

    PaymentInitiateResponse initiateBookingFeePayment(UUID bookingId, PaymentInitiateRequest request);

    PaymentVerificationResponse verifyPayment(UUID paymentId);

    PaymentVerificationResponse handleKhaltiCallback(String pidx);

    void refundBookingFeePayment(UUID bookingId, java.math.BigDecimal amount);
}
