package com.anush.hamrospace.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.repository.BookingRepository;
import com.anush.hamrospace.booking.service.BookingExpiryService;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.monitoring.MonitoringMetrics;
import com.anush.hamrospace.payment.dto.request.PaymentInitiateRequest;
import com.anush.hamrospace.payment.dto.response.PaymentInitiateResponse;
import com.anush.hamrospace.payment.dto.response.PaymentVerificationResponse;
import com.anush.hamrospace.payment.entity.Payment;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.enums.PaymentPurpose;
import com.anush.hamrospace.payment.enums.PaymentTransactionStatus;
import com.anush.hamrospace.payment.event.BookingPaymentCompletedEvent;
import com.anush.hamrospace.payment.gateway.PaymentGatewayClient;
import com.anush.hamrospace.payment.gateway.PaymentGatewayRegistry;
import com.anush.hamrospace.payment.gateway.PaymentInitiationCommand;
import com.anush.hamrospace.payment.gateway.PaymentInitiationResult;
import com.anush.hamrospace.payment.gateway.PaymentVerificationCommand;
import com.anush.hamrospace.payment.gateway.PaymentVerificationResult;
import com.anush.hamrospace.payment.repository.PaymentRepository;
import com.anush.hamrospace.payment.config.KhaltiProperties;
import com.anush.hamrospace.payment.service.impl.PaymentServiceImpl;
import com.anush.hamrospace.user.entity.Profile;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;

@ExtendWith(MockitoExtension.class)
class PaymentServiceImplTest {

    private static final UUID GUEST_ID = UUID.randomUUID();
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final UUID PAYMENT_ID = UUID.randomUUID();

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private PaymentGatewayRegistry gatewayRegistry;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private PaymentGatewayClient gatewayClient;
    @Mock
    private KhaltiProperties khaltiProperties;
    @Mock
    private BookingExpiryService bookingExpiryService;
    @Mock
    private MonitoringMetrics monitoringMetrics;

    @InjectMocks
    private PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        authenticate(GUEST_ID);
        org.mockito.Mockito.lenient().when(khaltiProperties.isEnabled()).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void initiateBookingFeePaymentCreatesPaymentAndReturnsRedirect() {
        Booking booking = pendingBooking();
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(paymentRepository.findTopByBookingIdAndPurposeAndStatusInAndDeletedAtIsNullOrderByCreatedAtDesc(
                eq(BOOKING_ID), eq(PaymentPurpose.BOOKING_FEE), any())).thenReturn(Optional.empty());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            if (p.getId() == null) p.setId(PAYMENT_ID);
            return p;
        });
        when(gatewayRegistry.get(PaymentGatewayType.KHALTI)).thenReturn(gatewayClient);
        when(gatewayClient.initiate(any(PaymentInitiationCommand.class)))
                .thenReturn(new PaymentInitiationResult("pidx_123", "https://khalti.test/pay", Instant.now().plusSeconds(900), "{}"));

        PaymentInitiateResponse response = service.initiateBookingFeePayment(BOOKING_ID,
                new PaymentInitiateRequest(PaymentGatewayType.KHALTI));

        assertThat(response.gateway()).isEqualTo(PaymentGatewayType.KHALTI);
        assertThat(response.status()).isEqualTo(PaymentTransactionStatus.PENDING);
        assertThat(response.redirectUrl()).isEqualTo("https://khalti.test/pay");
        assertThat(response.amount()).isEqualByComparingTo("50.00");

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentRepository, org.mockito.Mockito.atLeastOnce()).save(captor.capture());
        Payment saved = captor.getAllValues().get(captor.getAllValues().size() - 1);
        assertThat(saved.getGatewayTransactionId()).isEqualTo("pidx_123");
        assertThat(saved.getStatus()).isEqualTo(PaymentTransactionStatus.PENDING);
    }

    @Test
    void initiateBookingFeePaymentRejectsNonOwner() {
        Booking booking = pendingBooking();
        booking.getGuest().setId(UUID.randomUUID());
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.initiateBookingFeePayment(BOOKING_ID,
                new PaymentInitiateRequest(PaymentGatewayType.KHALTI)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void initiateBookingFeePaymentRejectsNonPendingBooking() {
        Booking booking = pendingBooking();
        booking.setStatus(BookingStatus.CONFIRMED);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.initiateBookingFeePayment(BOOKING_ID,
                new PaymentInitiateRequest(PaymentGatewayType.KHALTI)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("not waiting for payment");
    }

    @Test
    void verifyPaymentMarksBookingPaidAndPublishesEvent() {
        Booking booking = pendingBooking();
        Payment payment = pendingPayment(booking);
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gatewayRegistry.get(PaymentGatewayType.KHALTI)).thenReturn(gatewayClient);
        when(gatewayClient.verify(any(PaymentVerificationCommand.class)))
                .thenReturn(new PaymentVerificationResult(true, "Completed", "txn_123", new BigDecimal("50.00"), "NPR", "{}", null));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentVerificationResponse response = service.verifyPayment(PAYMENT_ID);

        assertThat(response.status()).isEqualTo(PaymentTransactionStatus.SUCCESS);
        assertThat(response.bookingFeeStatus()).isEqualTo(BookingFeeStatus.PAID);
        assertThat(booking.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.PAID);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAID);
        assertThat(booking.getBookingFeePaidAt()).isNotNull();
        assertThat(booking.getPaymentMethod()).isEqualTo(com.anush.hamrospace.common.enums.PaymentMethod.KHALTI);

        verify(monitoringMetrics).paymentResultAfterCommit(true);
        ArgumentCaptor<BookingPaymentCompletedEvent> eventCaptor = ArgumentCaptor.forClass(BookingPaymentCompletedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().bookingId()).isEqualTo(BOOKING_ID);
        assertThat(eventCaptor.getValue().gatewayReference()).isEqualTo("txn_123");
    }

    @Test
    void verifyPaymentMarksAcceptedMonthlyBookingPaid() {
        Booking booking = pendingBooking();
        booking.setStatus(BookingStatus.ACCEPTED);
        booking.setPaymentDueAt(Instant.now().plus(1, ChronoUnit.HOURS));
        Payment payment = pendingPayment(booking);
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gatewayRegistry.get(PaymentGatewayType.KHALTI)).thenReturn(gatewayClient);
        when(gatewayClient.verify(any(PaymentVerificationCommand.class)))
                .thenReturn(new PaymentVerificationResult(true, "Completed", "txn_123", new BigDecimal("50.00"), "NPR", "{}", null));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        service.verifyPayment(PAYMENT_ID);

        assertThat(booking.getStatus()).isEqualTo(BookingStatus.PAID);
        assertThat(booking.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.PAID);
        assertThat(booking.getBookingFeePaidAt()).isNotNull();
    }

    @Test
    void verifyPaymentExpiresOverdueAcceptedBooking() {
        Booking booking = pendingBooking();
        booking.setStatus(BookingStatus.ACCEPTED);
        booking.setPaymentDueAt(Instant.now().minus(1, ChronoUnit.HOURS));
        Payment payment = pendingPayment(booking);
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> service.verifyPayment(PAYMENT_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("expired");

        verify(bookingExpiryService).markExpired(BOOKING_ID);
        verify(gatewayRegistry, never()).get(any());
    }

    @Test
    void verifyPaymentIsIdempotentWhenAlreadySuccessful() {
        Booking booking = pendingBooking();
        booking.setBookingFeeStatus(BookingFeeStatus.PAID);
        Payment payment = pendingPayment(booking);
        payment.setStatus(PaymentTransactionStatus.SUCCESS);
        payment.setVerifiedAt(Instant.now());
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));

        PaymentVerificationResponse response = service.verifyPayment(PAYMENT_ID);

        assertThat(response.status()).isEqualTo(PaymentTransactionStatus.SUCCESS);
        verify(gatewayRegistry, never()).get(any());
        verify(eventPublisher, never()).publishEvent(any());
        verify(monitoringMetrics, never()).paymentResultAfterCommit(any(Boolean.class));
    }

    @Test
    void verifyPaymentRejectsAmountMismatch() {
        Booking booking = pendingBooking();
        Payment payment = pendingPayment(booking);
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gatewayRegistry.get(PaymentGatewayType.KHALTI)).thenReturn(gatewayClient);
        when(gatewayClient.verify(any(PaymentVerificationCommand.class)))
                .thenReturn(new PaymentVerificationResult(true, "Completed", "txn_123", new BigDecimal("10.00"), "NPR", "{}", null));

        assertThatThrownBy(() -> service.verifyPayment(PAYMENT_ID))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("amount does not match");
        assertThat(booking.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.PENDING);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void verifyPaymentMarksFailedWhenGatewayNotCompleted() {
        Booking booking = pendingBooking();
        Payment payment = pendingPayment(booking);
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gatewayRegistry.get(PaymentGatewayType.KHALTI)).thenReturn(gatewayClient);
        when(gatewayClient.verify(any(PaymentVerificationCommand.class)))
                .thenReturn(new PaymentVerificationResult(false, "User canceled", null, new BigDecimal("50.00"), "NPR", "{}", "Khalti payment status: User canceled"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentVerificationResponse response = service.verifyPayment(PAYMENT_ID);

        assertThat(response.status()).isEqualTo(PaymentTransactionStatus.CANCELLED);
        assertThat(booking.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.PENDING);
        verify(eventPublisher, never()).publishEvent(any());
        verify(monitoringMetrics).paymentResultAfterCommit(false);
    }

    @Test
    void repeatedFailureCallbackDoesNotCountPaymentFailureTwice() {
        Booking booking = pendingBooking();
        Payment payment = pendingPayment(booking);
        when(paymentRepository.findByIdForUpdate(PAYMENT_ID)).thenReturn(Optional.of(payment));
        when(gatewayRegistry.get(PaymentGatewayType.KHALTI)).thenReturn(gatewayClient);
        when(gatewayClient.verify(any(PaymentVerificationCommand.class)))
                .thenReturn(new PaymentVerificationResult(false, "User canceled", null, new BigDecimal("50.00"), "NPR", "{}", "Khalti payment status: User canceled"));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));

        service.verifyPayment(PAYMENT_ID);
        service.verifyPayment(PAYMENT_ID);

        verify(monitoringMetrics, times(1)).paymentResultAfterCommit(false);
    }

    @Test
    void handleKhaltiCallbackVerifiesByPidx() {
        Booking booking = pendingBooking();
        Payment payment = pendingPayment(booking);
        when(paymentRepository.findByGatewayTransactionIdForUpdate("pidx_123", PaymentGatewayType.KHALTI))
                .thenReturn(Optional.of(payment));
        when(gatewayRegistry.get(PaymentGatewayType.KHALTI)).thenReturn(gatewayClient);
        when(gatewayClient.verify(any(PaymentVerificationCommand.class)))
                .thenReturn(new PaymentVerificationResult(true, "Completed", "txn_123", new BigDecimal("50.00"), "NPR", "{}", null));
        when(paymentRepository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bookingRepository.save(any(Booking.class))).thenAnswer(inv -> inv.getArgument(0));

        PaymentVerificationResponse response = service.handleKhaltiCallback("pidx_123");

        assertThat(response.status()).isEqualTo(PaymentTransactionStatus.SUCCESS);
        verify(eventPublisher).publishEvent(any(BookingPaymentCompletedEvent.class));
    }

    private static Booking pendingBooking() {
        User guest = new User();
        guest.setId(GUEST_ID);
        guest.setEmail("guest@example.com");
        Profile profile = new Profile();
        profile.setFullName("Guest User");
        guest.setProfile(profile);

        Listing listing = new Listing();
        listing.setId(UUID.randomUUID());
        listing.setTitle("Sunny apartment");

        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setGuest(guest);
        booking.setListing(listing);
        booking.setStatus(BookingStatus.PENDING);
        booking.setBookingFeeStatus(BookingFeeStatus.PENDING);
        booking.setBookingFeeAmount(new BigDecimal("50.00"));
        booking.setMoveInDate(Instant.now().plus(30, ChronoUnit.DAYS));
        return booking;
    }

    private static Payment pendingPayment(Booking booking) {
        Payment payment = new Payment();
        payment.setId(PAYMENT_ID);
        payment.setBooking(booking);
        payment.setGateway(PaymentGatewayType.KHALTI);
        payment.setPurpose(PaymentPurpose.BOOKING_FEE);
        payment.setStatus(PaymentTransactionStatus.PENDING);
        payment.setAmount(new BigDecimal("50.00"));
        payment.setCurrency("NPR");
        payment.setGatewayTransactionId("pidx_123");
        payment.setRedirectUrl("https://khalti.test/pay");
        return payment;
    }

    private static void authenticate(UUID userId) {
        UserPrincipal principal = new UserPrincipal(
                userId, userId + "@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
