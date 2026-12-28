package com.anush.hamrospace.payment.service.impl;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.repository.BookingRepository;
import com.anush.hamrospace.booking.service.BookingExpiryService;
import com.anush.hamrospace.booking.util.BookingFeeBreakdown;
import com.anush.hamrospace.booking.util.BookingFeeCalculator;
import com.anush.hamrospace.common.enums.PaymentMethod;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.payment.config.KhaltiProperties;
import com.anush.hamrospace.payment.dto.request.PaymentInitiateRequest;
import com.anush.hamrospace.payment.dto.response.PaymentInitiateResponse;
import com.anush.hamrospace.payment.dto.response.PaymentVerificationResponse;
import com.anush.hamrospace.payment.entity.Payment;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.enums.PaymentPurpose;
import com.anush.hamrospace.payment.enums.PaymentTransactionStatus;
import com.anush.hamrospace.payment.event.BookingPaymentCompletedEvent;
import com.anush.hamrospace.payment.gateway.PaymentGatewayRegistry;
import com.anush.hamrospace.payment.gateway.PaymentInitiationCommand;
import com.anush.hamrospace.payment.gateway.PaymentInitiationResult;
import com.anush.hamrospace.payment.gateway.PaymentVerificationCommand;
import com.anush.hamrospace.payment.gateway.PaymentVerificationResult;
import com.anush.hamrospace.payment.repository.PaymentRepository;
import com.anush.hamrospace.payment.service.PaymentService;

import com.anush.hamrospace.monitoring.MonitoringMetrics;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class PaymentServiceImpl implements PaymentService {

    private static final List<PaymentTransactionStatus> ACTIVE_STATUSES = List.of(
            PaymentTransactionStatus.INITIATED,
            PaymentTransactionStatus.PENDING);

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final PaymentGatewayRegistry gatewayRegistry;
    private final ApplicationEventPublisher eventPublisher;
    private final KhaltiProperties khaltiProperties;
    private final BookingFeeCalculator feeCalculator;
    private final BookingExpiryService bookingExpiryService;
    private final MonitoringMetrics monitoringMetrics;

    @Override
    public PaymentInitiateResponse initiateBookingFeePayment(UUID bookingId, PaymentInitiateRequest request) {
        if (request == null || request.gateway() == null) {
            throw new BadRequestException("Payment gateway is required");
        }

        UUID currentUserId = SecurityUtil.getCurrentUserId();
        Booking booking = bookingRepository.findById(bookingId)
                .filter(b -> b.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found"));

        if (booking.getGuest() == null || !currentUserId.equals(booking.getGuest().getId())) {
            throw new AccessDeniedException("You do not have access to this booking");
        }

        if (request.gateway() == PaymentGatewayType.KHALTI && !khaltiProperties.isEnabled()) {
            throw new ConflictException("Online Khalti payment is currently disabled. Please choose cash on door.");
        }
        if ((booking.getPaymentMethod() == PaymentMethod.CASH
                || booking.getBookingFeeStatus() == BookingFeeStatus.NOT_REQUIRED)
                && booking.getStatus() == BookingStatus.ACCEPTED
                && request.gateway() == PaymentGatewayType.KHALTI
                && khaltiProperties.isEnabled()
                && booking.getMonthlyRent() != null) {
            BookingFeeBreakdown breakdown = feeCalculator.calculate(
                    booking.getPricingType() != null ? booking.getPricingType() : com.anush.hamrospace.listing.enums.PricingType.PER_MONTH,
                    booking.getMonthlyRent(),
                    booking.getNumberOfNights() != null ? booking.getNumberOfNights() : 1,
                    booking.getSecurityDepositAmount() != null
                            ? booking.getSecurityDepositAmount()
                            : (booking.getListing() != null ? booking.getListing().getDeposit() : null));
            booking.setPaymentMethod(PaymentMethod.KHALTI);
            booking.setBookingFeeStatus(BookingFeeStatus.PENDING);
            booking.setBookingFeeAmount(breakdown.bookingFeeAmount());
            booking.setPlatformFeeAmount(breakdown.platformFeeAmount());
            booking.setOwnerCreditAmount(breakdown.ownerCreditAmount());
            booking.setAmountDueAtCheckIn(breakdown.amountDueAtCheckIn());
            bookingRepository.save(booking);
        } else if (booking.getPaymentMethod() == PaymentMethod.CASH
                || booking.getBookingFeeStatus() == BookingFeeStatus.NOT_REQUIRED) {
            throw new ConflictException("This booking uses cash on door. No online payment is required.");
        }

        validateBookingPayable(booking);

        PaymentGatewayType gateway = request.gateway();
        PaymentPurpose purpose = PaymentPurpose.BOOKING_FEE;

        Payment payment = paymentRepository
                .findTopByBookingIdAndPurposeAndStatusInAndDeletedAtIsNullOrderByCreatedAtDesc(
                        booking.getId(), purpose, ACTIVE_STATUSES)
                .map(existing -> reuseOrExpire(existing, gateway))
                .orElseGet(() -> createPayment(booking, gateway, purpose));

        if (payment.getStatus() == PaymentTransactionStatus.PENDING
                && payment.getRedirectUrl() != null
                && gateway == payment.getGateway()) {
            return toInitiateResponse(payment);
        }

        PaymentInitiationCommand command = new PaymentInitiationCommand(
                payment.getId(),
                booking.getId(),
                gateway,
                purpose,
                payment.getAmount(),
                payment.getCurrency(),
                "booking-" + booking.getId(),
                "HamroSpace booking fee",
                resolveCustomerName(booking),
                resolveCustomerEmail(booking));

        PaymentInitiationResult result = gatewayRegistry.get(gateway).initiate(command);

        payment.setGatewayTransactionId(result.gatewayTransactionId());
        payment.setRedirectUrl(result.redirectUrl());
        payment.setExpiresAt(result.expiresAt());
        payment.setRawInitiateResponse(result.rawResponse());
        payment.setStatus(PaymentTransactionStatus.PENDING);
        payment.setInitiatedAt(Instant.now());
        payment.setFailureReason(null);

        Payment saved = paymentRepository.save(payment);
        return toInitiateResponse(saved);
    }

    @Override
    public PaymentVerificationResponse verifyPayment(UUID paymentId) {
        UUID currentUserId = SecurityUtil.getCurrentUserId();
        Payment payment = paymentRepository.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

        Booking booking = payment.getBooking();
        if (booking == null || booking.getGuest() == null || !currentUserId.equals(booking.getGuest().getId())) {
            throw new AccessDeniedException("You do not have access to this payment");
        }

        return verifyLockedPayment(payment);
    }

    @Override
    public PaymentVerificationResponse handleKhaltiCallback(String pidx) {
        if (pidx == null || pidx.isBlank()) {
            throw new BadRequestException("Missing payment reference");
        }

        Payment payment = paymentRepository
                .findByGatewayTransactionIdForUpdate(pidx, PaymentGatewayType.KHALTI)
                .orElseThrow(() -> new ResourceNotFoundException("Payment not found"));

        return verifyLockedPayment(payment);
    }

    private PaymentVerificationResponse verifyLockedPayment(Payment payment) {
        if (payment.getStatus() == PaymentTransactionStatus.SUCCESS) {
            return toVerificationResponse(payment, "Payment already verified");
        }
        if (payment.getGatewayTransactionId() == null || payment.getGatewayTransactionId().isBlank()) {
            throw new ConflictException("Payment has not been initiated with the gateway");
        }

        Booking bookingForPayment = payment.getBooking();
        if (bookingForPayment != null) {
            validateBookingPayable(bookingForPayment);
        }

        PaymentVerificationResult result = gatewayRegistry.get(payment.getGateway())
                .verify(new PaymentVerificationCommand(payment.getGatewayTransactionId()));

        payment.setRawVerifyResponse(result.rawResponse());
        payment.setGatewayReference(result.gatewayReference());

        Booking booking = payment.getBooking();
        if (booking == null || booking.getDeletedAt() != null) {
            boolean changed = payment.getStatus() != PaymentTransactionStatus.FAILED;
            payment.setStatus(PaymentTransactionStatus.FAILED);
            payment.setFailureReason("Booking not found for payment");
            paymentRepository.save(payment);
            if (changed) {
                monitoringMetrics.paymentResultAfterCommit(false);
            }
            throw new ResourceNotFoundException("Booking not found for payment");
        }

        if (!result.success()) {
            PaymentTransactionStatus failureStatus = mapFailureStatus(result.status());
            boolean changed = payment.getStatus() != failureStatus;
            payment.setStatus(failureStatus);
            payment.setFailureReason(result.failureReason());
            paymentRepository.save(payment);
            if (changed) {
                monitoringMetrics.paymentResultAfterCommit(false);
            }
            return toVerificationResponse(payment, result.failureReason() == null ? "Payment not completed" : result.failureReason());
        }

        validateVerifiedAmount(payment, result);

        boolean transitionedToSuccess = payment.getStatus() != PaymentTransactionStatus.SUCCESS;
        payment.setStatus(PaymentTransactionStatus.SUCCESS);
        payment.setVerifiedAt(Instant.now());
        payment.setFailureReason(null);

        booking.setBookingFeeStatus(BookingFeeStatus.PAID);
        booking.setBookingFeePaidAt(payment.getVerifiedAt());
        booking.setPaymentMethod(mapGatewayToPaymentMethod(payment.getGateway()));
        if (booking.getStatus() == BookingStatus.PENDING || booking.getStatus() == BookingStatus.ACCEPTED) {
            booking.setStatus(BookingStatus.PAID);
        }

        paymentRepository.save(payment);
        bookingRepository.save(booking);

        if (transitionedToSuccess) {
            monitoringMetrics.paymentResultAfterCommit(true);
            publishPaymentCompletedEvent(payment, booking);
        }

        return toVerificationResponse(payment, "Payment verified successfully");
    }

    private void validateBookingPayable(Booking booking) {
        boolean payableStatus = booking.getStatus() == BookingStatus.PENDING
                || booking.getStatus() == BookingStatus.ACCEPTED;
        if (!payableStatus) {
            throw new ConflictException("Booking is not waiting for payment");
        }
        if (booking.getStatus() == BookingStatus.ACCEPTED
                && booking.getPaymentDueAt() != null
                && booking.getPaymentDueAt().isBefore(Instant.now())) {
            // Commit the EXPIRED status in its own transaction; this method's
            // transaction rolls back when the ConflictException is thrown.
            bookingExpiryService.markExpired(booking.getId());
            throw new ConflictException("Payment window has expired for this booking");
        }
        if (booking.getBookingFeeStatus() != BookingFeeStatus.PENDING) {
            throw new ConflictException("Booking fee is not pending");
        }
        if (booking.getBookingFeeAmount() == null || booking.getBookingFeeAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new ConflictException("Booking fee amount is invalid");
        }
    }

    private Payment reuseOrExpire(Payment existing, PaymentGatewayType requestedGateway) {
        if (existing.getStatus() == PaymentTransactionStatus.SUCCESS) {
            throw new ConflictException("Booking fee has already been paid");
        }
        if (existing.getGateway() == requestedGateway) {
            return existing;
        }
        existing.setStatus(PaymentTransactionStatus.EXPIRED);
        existing.setFailureReason("Replaced by a different payment gateway");
        paymentRepository.save(existing);
        return createPayment(existing.getBooking(), requestedGateway, existing.getPurpose());
    }

    private Payment createPayment(Booking booking, PaymentGatewayType gateway, PaymentPurpose purpose) {
        Payment payment = new Payment();
        payment.setBooking(booking);
        payment.setGateway(gateway);
        payment.setPurpose(purpose);
        payment.setStatus(PaymentTransactionStatus.INITIATED);
        payment.setAmount(booking.getBookingFeeAmount());
        payment.setCurrency("NPR");
        payment.setInitiatedAt(Instant.now());
        return paymentRepository.save(payment);
    }

    private void validateVerifiedAmount(Payment payment, PaymentVerificationResult result) {
        if (result.amount() == null) {
            throw new ConflictException("Gateway did not return a payment amount");
        }
        if (payment.getAmount().compareTo(result.amount()) != 0) {
            log.warn("Payment amount mismatch: paymentId={} expected={} actual={}", payment.getId(), payment.getAmount(),
                    result.amount());
            throw new ConflictException("Verified payment amount does not match booking fee");
        }
        if (result.currency() != null && !result.currency().equalsIgnoreCase(payment.getCurrency())) {
            throw new ConflictException("Verified payment currency does not match booking fee");
        }
    }

    private PaymentTransactionStatus mapFailureStatus(String gatewayStatus) {
        if (gatewayStatus == null) {
            return PaymentTransactionStatus.FAILED;
        }
        return switch (gatewayStatus.toLowerCase()) {
            case "expired" -> PaymentTransactionStatus.EXPIRED;
            case "user canceled", "cancelled", "canceled" -> PaymentTransactionStatus.CANCELLED;
            case "pending", "initiated" -> PaymentTransactionStatus.PENDING;
            default -> PaymentTransactionStatus.FAILED;
        };
    }

    private PaymentMethod mapGatewayToPaymentMethod(PaymentGatewayType gateway) {
        return switch (gateway) {
            case KHALTI -> PaymentMethod.KHALTI;
            case ESEWA -> PaymentMethod.ESEWA;
        };
    }

    private void publishPaymentCompletedEvent(Payment payment, Booking booking) {
        String guestEmail = resolveCustomerEmail(booking);
        String guestName = resolveCustomerName(booking);
        String listingTitle = booking.getListing() == null ? "Listing" : booking.getListing().getTitle();
        UUID guestId = booking.getGuest() == null ? null : booking.getGuest().getId();

        eventPublisher.publishEvent(new BookingPaymentCompletedEvent(
                payment.getId(),
                booking.getId(),
                guestId,
                guestEmail,
                guestName,
                listingTitle,
                booking.getMoveInDate(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getGateway(),
                payment.getGatewayReference(),
                payment.getVerifiedAt()));
    }

    private String resolveCustomerEmail(Booking booking) {
        return booking.getGuest() == null ? null : booking.getGuest().getEmail();
    }

    private String resolveCustomerName(Booking booking) {
        if (booking.getGuest() == null || booking.getGuest().getProfile() == null) {
            return null;
        }
        return booking.getGuest().getProfile().getFullName();
    }

    private PaymentInitiateResponse toInitiateResponse(Payment payment) {
        return new PaymentInitiateResponse(
                payment.getId(),
                payment.getBooking().getId(),
                payment.getGateway(),
                payment.getPurpose(),
                payment.getStatus(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getRedirectUrl(),
                payment.getExpiresAt());
    }

    private PaymentVerificationResponse toVerificationResponse(Payment payment, String message) {
        Booking booking = payment.getBooking();
        return new PaymentVerificationResponse(
                payment.getId(),
                booking == null ? null : booking.getId(),
                payment.getGateway(),
                payment.getPurpose(),
                payment.getStatus(),
                booking == null ? null : booking.getStatus(),
                booking == null ? null : booking.getBookingFeeStatus(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getGatewayReference(),
                payment.getVerifiedAt(),
                message);
    }

    @Override
    public void refundBookingFeePayment(UUID bookingId, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return; // nothing to refund via gateway
        }
        Payment payment = paymentRepository
                .findTopByBookingIdAndPurposeAndStatusInAndDeletedAtIsNullOrderByCreatedAtDesc(
                        bookingId,
                        PaymentPurpose.BOOKING_FEE,
                        List.of(PaymentTransactionStatus.SUCCESS))
                .orElseThrow(() -> new ConflictException("No successful booking payment found to refund via gateway"));

        var gateway = gatewayRegistry.get(payment.getGateway());
        com.anush.hamrospace.payment.gateway.PaymentRefundResult result;
        try {
            result = gateway.refund(new com.anush.hamrospace.payment.gateway.PaymentRefundCommand(
                    payment.getGatewayTransactionId(),
                    payment.getGatewayReference(),
                    amount));
        } catch (UnsupportedOperationException ex) {
            throw new ConflictException("Refund via gateway is not supported for " + payment.getGateway());
        }

        if (result == null || !result.success()) {
            String reason = result == null ? "Unknown refund failure" : result.failureReason();
            throw new ConflictException("Gateway refund failed: " + (reason == null ? "unknown error" : reason));
        }
        log.info("Gateway refund succeeded for booking {} payment {} amount {}", bookingId, payment.getId(), amount);
    }
}
