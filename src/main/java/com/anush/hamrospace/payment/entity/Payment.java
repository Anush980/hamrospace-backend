package com.anush.hamrospace.payment.entity;

import java.math.BigDecimal;
import java.time.Instant;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.enums.PaymentPurpose;
import com.anush.hamrospace.payment.enums.PaymentTransactionStatus;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "payments", indexes = {
        @Index(name = "idx_payments_booking_id", columnList = "booking_id"),
        @Index(name = "idx_payments_gateway_txn_id", columnList = "gateway_transaction_id")
})
public class Payment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "booking_id", nullable = false)
    private Booking booking;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentGatewayType gateway;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentPurpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentTransactionStatus status = PaymentTransactionStatus.INITIATED;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 10)
    private String currency = "NPR";

    /**
     * Gateway-side identifier used for lookup, e.g. Khalti pidx.
     */
    @Column(name = "gateway_transaction_id")
    private String gatewayTransactionId;

    /**
     * Gateway-side reference after verification, e.g. Khalti transaction_id.
     */
    @Column(name = "gateway_reference")
    private String gatewayReference;

    @Column(name = "redirect_url", length = 1000)
    private String redirectUrl;

    @Column(name = "initiated_at")
    private Instant initiatedAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "raw_initiate_response", columnDefinition = "TEXT")
    private String rawInitiateResponse;

    @Column(name = "raw_verify_response", columnDefinition = "TEXT")
    private String rawVerifyResponse;
}
