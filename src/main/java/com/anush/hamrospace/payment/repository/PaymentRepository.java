package com.anush.hamrospace.payment.repository;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.payment.entity.Payment;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.enums.PaymentPurpose;
import com.anush.hamrospace.payment.enums.PaymentTransactionStatus;

import jakarta.persistence.LockModeType;

public interface PaymentRepository extends AbstractRepository<Payment> {

    Optional<Payment> findByIdAndDeletedAtIsNull(UUID id);

    Optional<Payment> findByGatewayTransactionIdAndGatewayAndDeletedAtIsNull(String gatewayTransactionId,
            PaymentGatewayType gateway);

    Optional<Payment> findTopByBookingIdAndPurposeAndStatusInAndDeletedAtIsNullOrderByCreatedAtDesc(
            UUID bookingId,
            PaymentPurpose purpose,
            Collection<PaymentTransactionStatus> statuses);

    java.util.List<Payment> findByBookingIdAndPurposeAndStatusInAndDeletedAtIsNull(
            UUID bookingId,
            PaymentPurpose purpose,
            Collection<PaymentTransactionStatus> statuses);

    Optional<Payment> findTopByBookingIdAndPurposeAndDeletedAtIsNullOrderByCreatedAtDesc(UUID bookingId,
            PaymentPurpose purpose);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id and p.deletedAt is null")
    Optional<Payment> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.gatewayTransactionId = :gatewayTransactionId and p.gateway = :gateway and p.deletedAt is null")
    Optional<Payment> findByGatewayTransactionIdForUpdate(@Param("gatewayTransactionId") String gatewayTransactionId,
            @Param("gateway") PaymentGatewayType gateway);
}
