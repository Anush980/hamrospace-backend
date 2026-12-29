package com.anush.hamrospace.booking.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.booking.dto.request.BookingCancelRequest;
import com.anush.hamrospace.booking.dto.request.BookingCreateRequest;
import com.anush.hamrospace.booking.dto.request.BookingFilterRequest;
import com.anush.hamrospace.booking.dto.response.BookingDetailedResponse;
import com.anush.hamrospace.booking.dto.response.BookingSummaryResponse;
import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.mapper.BookingMapper;
import com.anush.hamrospace.booking.repository.BookingRepository;
import com.anush.hamrospace.booking.service.impl.BookingServiceImpl;
import com.anush.hamrospace.booking.util.BookingFeeCalculator;
import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.pagination.PaginationUtil;
import com.anush.hamrospace.core.config.booking.BookingProperties;
import com.anush.hamrospace.core.exception.http.AccessDeniedException;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.event.BookingNotificationEvent;
import com.anush.hamrospace.review.entity.Review;
import com.anush.hamrospace.review.repository.ReviewRepository;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;

@ExtendWith(MockitoExtension.class)
class BookingServiceImplTest {

    private static final UUID GUEST_ID = UUID.randomUUID();
    private static final UUID HOST_ID = UUID.randomUUID();
    private static final UUID OTHER_USER_ID = UUID.randomUUID();
    private static final UUID LISTING_ID = UUID.randomUUID();
    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final BigDecimal RENT = new BigDecimal("1000.00");

    @Mock
    private UserRepository userRepository;
    @Mock
    private BookingRepository bookingRepository;
    @Mock
    private BookingMapper bookingMapper;
    @Mock
    private ListingRepository listingRepository;
    @Mock
    private BookingProperties bookingProperties;
    @Mock
    private ReviewRepository reviewRepository;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private com.anush.hamrospace.payment.service.PaymentService paymentService;
    @Mock
    private com.anush.hamrospace.payment.repository.PaymentRepository paymentRepository;

    private BookingServiceImpl service;

    @BeforeEach
    void setUp() {
        authenticate(GUEST_ID);

        BookingProperties defaults = new BookingProperties();
        lenient().when(bookingProperties.getPlatformFee()).thenReturn(defaults.getPlatformFee());
        lenient().when(bookingProperties.getMonthlyMinRent()).thenReturn(defaults.getMonthlyMinRent());
        lenient().when(bookingProperties.getPaymentWindowHours()).thenReturn(defaults.getPaymentWindowHours());

        BookingFeeCalculator feeCalculator = new BookingFeeCalculator(bookingProperties);
        service = new BookingServiceImpl(
                userRepository, bookingRepository, bookingMapper, listingRepository, bookingProperties,
                feeCalculator, reviewRepository, eventPublisher, paymentService,
                new com.anush.hamrospace.payment.config.KhaltiProperties(), paymentRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ── createBooking ────────────────────────────────────────────────────────

    @Test
    void createBookingDerivesRentAndRoundedFeeAndDefaultsGuestCount() {
        BookingCreateRequest request = bookingRequest(null);
        Listing listing = bookableListing();
        BookingDetailedResponse expected = mock(BookingDetailedResponse.class);

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(listing));
        when(bookingMapper.toEntity(request)).thenReturn(new Booking());
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class))).thenReturn(expected);

        BookingDetailedResponse result = service.createBooking(request);

        assertThat(result).isSameAs(expected);
        ArgumentCaptor<Booking> captor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(captor.capture());
        Booking saved = captor.getValue();
        assertThat(saved.getGuest().getId()).isEqualTo(GUEST_ID);
        assertThat(saved.getListing()).isSameAs(listing);
        assertThat(saved.getMonthlyRent()).isEqualByComparingTo("1000.00");
        assertThat(saved.getBookingFeeAmount()).isEqualByComparingTo("0");
        assertThat(saved.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.NOT_REQUIRED);
        assertThat(saved.getPaymentMethod()).isEqualTo(com.anush.hamrospace.common.enums.PaymentMethod.CASH);
        assertThat(saved.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(saved.getNumberOfGuests()).isEqualTo(1);
    }

    @Test
    void createBookingKeepsRequestedGuestCountWithinListingCapacity() {
        BookingCreateRequest request = bookingRequest(3);
        BookingDetailedResponse expected = mock(BookingDetailedResponse.class);

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(bookableListing()));
        when(bookingMapper.toEntity(request)).thenReturn(new Booking());
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class))).thenReturn(expected);

        assertThat(service.createBooking(request)).isSameAs(expected);

        ArgumentCaptor<Booking> captor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(captor.capture());
        assertThat(captor.getValue().getNumberOfGuests()).isEqualTo(3);
        assertThat(captor.getValue().getBookingFeeAmount()).isEqualByComparingTo("0");
        assertThat(captor.getValue().getBookingFeeStatus()).isEqualTo(BookingFeeStatus.NOT_REQUIRED);
    }

    @Test
    void createBookingFailsWhenListingDoesNotExist() {
        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createBooking(bookingRequest(1)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBookingRejectsInactiveListing() {
        assertCreateConflict(listing -> listing.setActive(false));
    }

    @Test
    void createBookingRejectsUnavailableListing() {
        assertCreateConflict(listing -> listing.setAvailable(false));
    }

    @Test
    void createBookingRejectsPendingListing() {
        assertCreateConflict(listing -> listing.setStatus(ListingStatus.PENDING));
    }

    @Test
    void createBookingRejectsMoveInBeforeAvailableFrom() {
        Listing listing = bookableListing();
        listing.setAvailableFrom(Instant.now().plus(10, ChronoUnit.DAYS));
        BookingCreateRequest request = new BookingCreateRequest(
                LISTING_ID, Instant.now().plus(1, ChronoUnit.DAYS), 1, null);

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(listing));

        assertThatThrownBy(() -> service.createBooking(request)).isInstanceOf(ConflictException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBookingRejectsTooManyGuests() {
        Listing listing = bookableListing();
        listing.setSpecifications(Map.of("max_guests", 2));

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(listing));

        assertThatThrownBy(() -> service.createBooking(bookingRequest(3)))
                .isInstanceOf(ConflictException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBookingRejectsListingAlreadyConfirmedByAnotherBooking() {
        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(bookableListing()));
        when(bookingRepository.existsByListingIdAndStatusIn(eq(LISTING_ID), anyCollection()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.createBooking(bookingRequest(1)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already reserved");
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBookingRejectsInquiryListings() {
        Listing listing = bookableListing();
        listing.setBookingMode(BookingMode.INQUIRY);

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(listing));

        assertThatThrownBy(() -> service.createBooking(bookingRequest(1)))
                .isInstanceOf(BadRequestException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBookingRejectsOnlinePaymentMethodWhenCashOnly() {
        BookingCreateRequest request = new BookingCreateRequest(
                LISTING_ID, Instant.now().plus(30, ChronoUnit.DAYS), 1, "Please call first", null, true,
                com.anush.hamrospace.common.enums.PaymentMethod.KHALTI);

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(bookableListing()));

        assertThatThrownBy(() -> service.createBooking(request)).isInstanceOf(BadRequestException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void createBookingCreatesDirectBookingConfirmedWithCashOnDoor() {
        BookingCreateRequest request = bookingRequest(2);

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(bookableListing()));
        when(bookingMapper.toEntity(request)).thenReturn(new Booking());
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class))).thenReturn(mock(BookingDetailedResponse.class));

        service.createBooking(request);

        ArgumentCaptor<Booking> captor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(captor.capture());
        Booking saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(saved.getPricingType()).isEqualTo(PricingType.PER_MONTH);
        assertThat(saved.getBookingFeeAmount()).isEqualByComparingTo("0");
        assertThat(saved.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.NOT_REQUIRED);
        assertThat(saved.getPaymentMethod()).isEqualTo(com.anush.hamrospace.common.enums.PaymentMethod.CASH);
        assertThat(saved.getTotalPrice()).isEqualByComparingTo("1000.00");
        assertThat(saved.getAmountDueAtCheckIn()).isEqualByComparingTo("1000.00");
        assertThat(saved.isHouseRulesAccepted()).isTrue();
        assertThat(saved.getPaymentDueAt()).isNull();
    }

    @Test
    void createBookingCreatesPerNightDirectBookingWithCappedFee() {
        Listing listing = bookableListing();
        listing.setPricingType(PricingType.PER_NIGHT);
        listing.setRent(new BigDecimal("500.00"));
        BookingCreateRequest request = new BookingCreateRequest(
                LISTING_ID, Instant.now().plus(30, ChronoUnit.DAYS), 2, "Weekend stay", 3, null);

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(listing));
        when(bookingMapper.toEntity(request)).thenReturn(new Booking());
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class))).thenReturn(mock(BookingDetailedResponse.class));

        service.createBooking(request);

        ArgumentCaptor<Booking> captor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(captor.capture());
        Booking saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(saved.getPricingType()).isEqualTo(PricingType.PER_NIGHT);
        assertThat(saved.getNumberOfNights()).isEqualTo(3);
        assertThat(saved.getTotalPrice()).isEqualByComparingTo("1500.00");
        assertThat(saved.getBookingFeeAmount()).isEqualByComparingTo("0");
        assertThat(saved.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.NOT_REQUIRED);
        assertThat(saved.getAmountDueAtCheckIn()).isEqualByComparingTo("1500.00");
    }

    // ── cancelBooking ────────────────────────────────────────────────────────

    @Test
    void cancelBookingRefundsPaidFeeAndPersistsCancellationDetails() {
        Booking booking = booking(BookingStatus.CONFIRMED, BookingFeeStatus.PAID);
        BookingDetailedResponse expected = mock(BookingDetailedResponse.class);
        BookingCancelRequest request = new BookingCancelRequest("Plans changed");

        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class))).thenReturn(expected);

        assertThat(service.cancelBooking(BOOKING_ID, request)).isSameAs(expected);

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getCancellationReason()).isEqualTo("Plans changed");
        assertThat(booking.getCancelledAt()).isNotNull();
        assertThat(booking.getRefundAmount()).isEqualByComparingTo("50.00");
        assertThat(booking.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.REFUND_PENDING);
    }

    @Test
    void cancelBookingWithUnpaidFeeUsesZeroRefund() {
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PENDING);
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.cancelBooking(BOOKING_ID, new BookingCancelRequest("Not needed anymore"));

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(booking.getRefundAmount()).isEqualByComparingTo("0");
        assertThat(booking.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.PENDING);
    }

    @Test
    void cancelBookingRejectsInvalidStatus() {
        Booking booking = booking(BookingStatus.CHECKED_IN, BookingFeeStatus.PAID);
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.cancelBooking(BOOKING_ID, new BookingCancelRequest("Too late")))
                .isInstanceOf(ConflictException.class);
        verify(bookingRepository, never()).save(any());
    }

    // ── host actions ─────────────────────────────────────────────────────────

    @Test
    void acceptBookingSetsAcceptedStatusAndPaymentWindow() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.REQUESTED, BookingFeeStatus.PENDING);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.acceptBooking(BOOKING_ID);

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.ACCEPTED);
        assertThat(booking.getAcceptedAt()).isNotNull();
        assertThat(booking.getPaymentDueAt()).isAfter(Instant.now().plus(23, ChronoUnit.HOURS));
    }

    @Test
    void counterOfferRejectsNonNegotiableListing() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.REQUESTED, BookingFeeStatus.PENDING);
        booking.getListing().setNegotiable(false);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.counterOffer(BOOKING_ID, new BigDecimal("40000")))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("non-negotiable");
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void acceptCounterOfferWaitsForGuestToChoosePayment() {
        Booking booking = booking(BookingStatus.REQUESTED, BookingFeeStatus.NOT_REQUIRED);
        booking.setCounterPrice(new BigDecimal("900.00"));
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(booking));
        when(bookingRepository.existsByListingIdAndStatusIn(eq(LISTING_ID), anyCollection()))
                .thenReturn(false);
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.acceptCounterOffer(BOOKING_ID);

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.ACCEPTED);
        assertThat(booking.getMonthlyRent()).isEqualByComparingTo("900.00");
        assertThat(booking.getPaymentDueAt()).isAfter(Instant.now().plus(23, ChronoUnit.HOURS));
    }

    @Test
    void guestCanConfirmAcceptedCashBooking() {
        Booking booking = booking(BookingStatus.ACCEPTED, BookingFeeStatus.NOT_REQUIRED);
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.confirmBooking(BOOKING_ID);

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getPaymentMethod()).isEqualTo(
                com.anush.hamrospace.common.enums.PaymentMethod.CASH);
        assertThat(booking.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.NOT_REQUIRED);
        assertThat(booking.getPaymentDueAt()).isNull();
    }

    @Test
    void guestCanSwitchToCashAfterStartingKhaltiPayment() {
        Booking booking = booking(BookingStatus.ACCEPTED, BookingFeeStatus.PENDING);
        booking.setPaymentMethod(com.anush.hamrospace.common.enums.PaymentMethod.KHALTI);
        booking.setBookingFeeAmount(new BigDecimal("100.00"));
        booking.setPlatformFeeAmount(new BigDecimal("10.00"));
        booking.setOwnerCreditAmount(new BigDecimal("90.00"));
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        com.anush.hamrospace.payment.entity.Payment stale = new com.anush.hamrospace.payment.entity.Payment();
        stale.setStatus(com.anush.hamrospace.payment.enums.PaymentTransactionStatus.PENDING);
        when(paymentRepository.findByBookingIdAndPurposeAndStatusInAndDeletedAtIsNull(
                eq(BOOKING_ID),
                eq(com.anush.hamrospace.payment.enums.PaymentPurpose.BOOKING_FEE),
                anyCollection()))
                .thenReturn(List.of(stale));

        service.confirmBooking(BOOKING_ID);

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(booking.getPaymentMethod()).isEqualTo(
                com.anush.hamrospace.common.enums.PaymentMethod.CASH);
        assertThat(booking.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.NOT_REQUIRED);
        assertThat(booking.getBookingFeeAmount()).isEqualByComparingTo("0");
        assertThat(booking.getPaymentDueAt()).isNull();
        assertThat(stale.getStatus()).isEqualTo(com.anush.hamrospace.payment.enums.PaymentTransactionStatus.CANCELLED);
        assertThat(stale.getFailureReason()).isEqualTo("Guest switched to cash on door");
        verify(paymentRepository).saveAll(List.of(stale));
    }

    @Test
    void rejectBookingSetsRejectedStatusForUnpaidRequest() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.REQUESTED, BookingFeeStatus.PENDING);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.rejectBooking(BOOKING_ID, new BookingCancelRequest("Not a fit"));

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.REJECTED);
        assertThat(booking.getCancellationReason()).isEqualTo("Not a fit");
    }

    @Test
    void confirmBookingTransitionsPendingToConfirmed() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PENDING);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.confirmBooking(BOOKING_ID);

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CONFIRMED);

        ArgumentCaptor<BookingNotificationEvent> eventCaptor =
                ArgumentCaptor.forClass(BookingNotificationEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        BookingNotificationEvent event = eventCaptor.getValue();
        assertThat(event.recipientId()).isEqualTo(GUEST_ID);
        assertThat(event.type()).isEqualTo(NotificationType.BOOKING_CONFIRMED);
        assertThat(event.bookingId()).isEqualTo(BOOKING_ID);
        assertThat(event.title()).contains("confirmed");
    }

    @Test
    void confirmBookingDeniesNonHost() {
        authenticate(OTHER_USER_ID);
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PENDING);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, OTHER_USER_ID))
                .thenReturn(Optional.empty());
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.confirmBooking(BOOKING_ID))
                .isInstanceOf(AccessDeniedException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void confirmBookingRejectsWrongStatus() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.CONFIRMED, BookingFeeStatus.PENDING);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.confirmBooking(BOOKING_ID))
                .isInstanceOf(ConflictException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void confirmCheckInRequiresConfirmedStatusAndSetsTimestamp() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.CONFIRMED, BookingFeeStatus.PENDING);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.confirmCheckIn(BOOKING_ID);

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CHECKED_IN);
        assertThat(booking.getCheckedInAt()).isNotNull();
    }

    @Test
    void confirmCheckInAllowsPaidBooking() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.PAID, BookingFeeStatus.PAID);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.confirmCheckIn(BOOKING_ID);

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.CHECKED_IN);
        assertThat(booking.getCheckedInAt()).isNotNull();
    }

    @Test
    void confirmCheckInRejectsPendingBooking() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PENDING);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.confirmCheckIn(BOOKING_ID))
                .isInstanceOf(ConflictException.class);
        verify(bookingRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = BookingStatus.class, names = { "PENDING", "CONFIRMED" })
    void markNoShowAllowsPendingAndConfirmedBookings(BookingStatus status) {
        authenticate(HOST_ID);
        Booking booking = booking(status, BookingFeeStatus.PENDING);
        booking.setMoveInDate(Instant.now().minus(2, ChronoUnit.DAYS)); // move-in date passed
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.markNoShow(BOOKING_ID);

        verify(bookingRepository).save(booking);
        assertThat(booking.getStatus()).isEqualTo(BookingStatus.NO_SHOW);
    }

    @Test
    void markNoShowRejectsCheckedInBooking() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.CHECKED_IN, BookingFeeStatus.PENDING);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.markNoShow(BOOKING_ID))
                .isInstanceOf(ConflictException.class);
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void markBookingFeePaidPersistsPaidStatus() {
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PENDING);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        service.markBookingFeePaid(BOOKING_ID);

        verify(bookingRepository).save(booking);
        assertThat(booking.getBookingFeeStatus()).isEqualTo(BookingFeeStatus.PAID);
    }

    @Test
    void markBookingFeePaidRejectsAlreadyPaidBooking() {
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PAID);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.markBookingFeePaid(BOOKING_ID))
                .isInstanceOf(ConflictException.class);
        verify(bookingRepository, never()).save(any());
    }

    // ── reads ────────────────────────────────────────────────────────────────

    @SuppressWarnings({ "rawtypes", "unchecked" })
    @Test
    void getMyBookingsUsesCurrentGuestIdInSpecificationAndMapsPage() {
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PENDING);
        BookingSummaryResponse summary = mock(BookingSummaryResponse.class);
        PaginationRequest paginationRequest = new PaginationRequest();
        paginationRequest.setPageNumber(2);
        paginationRequest.setPageSize(5);
        Pageable pageable = PaginationUtil.of(paginationRequest);

        when(bookingRepository.findAll(any(Specification.class), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(booking), pageable, 1));
        when(bookingMapper.toSummaryResponse(booking)).thenReturn(summary);

        PageResponse<BookingSummaryResponse> result = service.getMyBookings(
                new BookingFilterRequest(null, null, null, null), paginationRequest);

        assertThat(result.getContent()).containsExactly(summary);
        assertThat(result.getPage()).isEqualTo(2);
        assertThat(result.getSize()).isEqualTo(5);

        ArgumentCaptor<Specification> specCaptor = ArgumentCaptor.forClass(Specification.class);
        verify(bookingRepository).findAll(specCaptor.capture(), eq(pageable));

        Root root = mock(Root.class);
        Path guestPath = mock(Path.class);
        Path guestIdPath = mock(Path.class);
        when(root.get("deletedAt")).thenReturn(mock(Path.class));
        when(root.get("guest")).thenReturn(guestPath);
        when(guestPath.get("id")).thenReturn(guestIdPath);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        specCaptor.getValue().toPredicate(root, null, cb);
        verify(cb).equal(guestIdPath, GUEST_ID);
    }

    @Test
    void getBookingByIdAllowsGuest() {
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PENDING);
        BookingDetailedResponse expected = mock(BookingDetailedResponse.class);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingMapper.toDetailedResponse(booking)).thenReturn(expected);

        assertThat(service.getBookingById(BOOKING_ID)).isSameAs(expected);
    }

    @Test
    void getBookingByIdAllowsHost() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.CONFIRMED, BookingFeeStatus.PENDING);
        BookingDetailedResponse expected = mock(BookingDetailedResponse.class);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingMapper.toDetailedResponse(booking)).thenReturn(expected);

        assertThat(service.getBookingById(BOOKING_ID)).isSameAs(expected);
    }

    @Test
    void getBookingByIdMarksCompletedPaidBookingAsReviewable() {
        Booking booking = booking(BookingStatus.COMPLETED, BookingFeeStatus.PAID);
        BookingDetailedResponse mapped = mock(BookingDetailedResponse.class);
        BookingDetailedResponse enriched = mock(BookingDetailedResponse.class);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingMapper.toDetailedResponse(booking)).thenReturn(mapped);
        when(reviewRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.empty());
        when(mapped.withReviewInfo(true, null)).thenReturn(enriched);

        assertThat(service.getBookingById(BOOKING_ID)).isSameAs(enriched);
        verify(mapped).withReviewInfo(true, null);
    }

    @Test
    void getBookingByIdExposesReviewIdAndDisablesReviewWhenAlreadyReviewed() {
        Booking booking = booking(BookingStatus.COMPLETED, BookingFeeStatus.PAID);
        UUID reviewId = UUID.randomUUID();
        Review review = new Review();
        review.setId(reviewId);
        BookingDetailedResponse mapped = mock(BookingDetailedResponse.class);
        BookingDetailedResponse enriched = mock(BookingDetailedResponse.class);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingMapper.toDetailedResponse(booking)).thenReturn(mapped);
        when(reviewRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(review));
        when(mapped.withReviewInfo(false, reviewId)).thenReturn(enriched);

        assertThat(service.getBookingById(BOOKING_ID)).isSameAs(enriched);
        verify(mapped).withReviewInfo(false, reviewId);
    }

    @Test
    void getBookingByIdDisablesReviewWhenPreviousReviewWasRemovedByAdmin() {
        Booking booking = booking(BookingStatus.COMPLETED, BookingFeeStatus.PAID);
        Review removed = new Review();
        removed.setId(UUID.randomUUID());
        removed.setDeletedAt(java.time.Instant.now());
        BookingDetailedResponse mapped = mock(BookingDetailedResponse.class);
        BookingDetailedResponse enriched = mock(BookingDetailedResponse.class);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingMapper.toDetailedResponse(booking)).thenReturn(mapped);
        when(reviewRepository.findByBookingId(BOOKING_ID)).thenReturn(Optional.of(removed));
        when(mapped.withReviewInfo(false, null)).thenReturn(enriched);

        assertThat(service.getBookingById(BOOKING_ID)).isSameAs(enriched);
        verify(mapped).withReviewInfo(false, null);
    }

    @Test
    void getBookingByIdAllowsAdmin() {
        UUID adminId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(
                adminId, "admin@example.com", UserRole.ADMIN, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PENDING);
        BookingDetailedResponse expected = mock(BookingDetailedResponse.class);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));
        when(bookingMapper.toDetailedResponse(booking)).thenReturn(expected);

        assertThat(service.getBookingById(BOOKING_ID)).isSameAs(expected);
    }

    @Test
    void getBookingByIdDeniesUnrelatedUser() {
        authenticate(OTHER_USER_ID);
        Booking booking = booking(BookingStatus.PENDING, BookingFeeStatus.PENDING);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> service.getBookingById(BOOKING_ID))
                .isInstanceOf(AccessDeniedException.class);
        verify(bookingMapper, never()).toDetailedResponse(any());
    }

    @Test
    void getBookingByIdFailsWhenBookingIsMissing() {
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.empty());
        when(bookingRepository.findByIdAndGuestIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.empty());
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, GUEST_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getBookingById(BOOKING_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ── fixtures ─────────────────────────────────────────────────────────────

    private void assertCreateConflict(Consumer<Listing> mutation) {
        Listing listing = bookableListing();
        mutation.accept(listing);
        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(listing));

        assertThatThrownBy(() -> service.createBooking(bookingRequest(1)))
                .isInstanceOf(ConflictException.class);
        verify(bookingRepository, never()).save(any());
    }

    private void saveReturnsArgument() {
        when(bookingRepository.save(any(Booking.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static BookingCreateRequest bookingRequest(Integer numberOfGuests) {
        return new BookingCreateRequest(
                LISTING_ID, Instant.now().plus(30, ChronoUnit.DAYS), numberOfGuests, "Please call first", null, true);
    }

    private static Booking booking(BookingStatus status, BookingFeeStatus feeStatus) {
        Booking booking = new Booking();
        booking.setId(BOOKING_ID);
        booking.setGuest(user(GUEST_ID));
        booking.setListing(bookableListing());
        booking.setPricingType(PricingType.PER_MONTH);
        booking.setMonthlyRent(RENT);
        booking.setBookingFeeAmount(new BigDecimal("50.00"));
        booking.setBookingFeeStatus(feeStatus);
        if (feeStatus == BookingFeeStatus.PAID) {
            booking.setBookingFeePaidAt(Instant.now());
        }
        booking.setStatus(status);
        booking.setMoveInDate(Instant.now().plus(30, ChronoUnit.DAYS));
        booking.setNumberOfGuests(1);
        return booking;
    }

    private static Listing bookableListing() {
        Listing listing = new Listing();
        listing.setId(LISTING_ID);
        listing.setHost(user(HOST_ID));
        listing.setTitle("Sunny apartment");
        listing.setAddress("Kathmandu");
        listing.setRent(RENT);
        listing.setPricingType(PricingType.PER_MONTH);
        listing.setSpecifications(Map.of("max_guests", 4));
        listing.setActive(true);
        listing.setAvailable(true);
        listing.setStatus(ListingStatus.ACTIVE);
        listing.setAvailableFrom(Instant.now().minus(1, ChronoUnit.DAYS));
        return listing;
    }

    @Test
    void rejectPaidBookingNotifiesGuestNotHost() {
        authenticate(HOST_ID);
        Booking booking = booking(BookingStatus.PAID, BookingFeeStatus.PAID);
        when(bookingRepository.findByIdAndListingHostIdAndDeletedAtIsNull(BOOKING_ID, HOST_ID))
                .thenReturn(Optional.of(booking));
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.rejectBooking(BOOKING_ID, new BookingCancelRequest("Unavailable"));

        ArgumentCaptor<BookingNotificationEvent> eventCaptor =
                ArgumentCaptor.forClass(BookingNotificationEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().recipientId()).isEqualTo(GUEST_ID);
        assertThat(eventCaptor.getValue().type()).isEqualTo(NotificationType.BOOKING_CANCELLED);
    }

    @Test
    void createDirectBookingNotifiesBothHostAndGuest() {
        BookingCreateRequest request = bookingRequest(1);
        Listing l = bookableListing();
        l.setBookingMode(com.anush.hamrospace.listing.enums.BookingMode.DIRECT);

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(l));
        when(bookingMapper.toEntity(request)).thenReturn(new Booking());
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.createBooking(request);

        ArgumentCaptor<BookingNotificationEvent> eventCaptor =
                ArgumentCaptor.forClass(BookingNotificationEvent.class);
        verify(eventPublisher, org.mockito.Mockito.times(2)).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues())
                .extracting(BookingNotificationEvent::recipientId)
                .containsExactlyInAnyOrder(HOST_ID, GUEST_ID);
    }

    @Test
    void createBookingSnapshotsSecurityDepositAndSurvivesListingEdit() {
        BookingCreateRequest request = bookingRequest(1);
        Listing l = bookableListing();
        l.setDeposit(new BigDecimal("20000"));
        l.setRent(new BigDecimal("10000"));

        when(userRepository.findById(GUEST_ID)).thenReturn(Optional.of(user(GUEST_ID)));
        when(listingRepository.findByIdForUpdate(LISTING_ID)).thenReturn(Optional.of(l));
        when(bookingMapper.toEntity(request)).thenReturn(new Booking());
        saveReturnsArgument();
        when(bookingMapper.toDetailedResponse(any(Booking.class)))
                .thenReturn(mock(BookingDetailedResponse.class));

        service.createBooking(request);

        ArgumentCaptor<Booking> savedCaptor = ArgumentCaptor.forClass(Booking.class);
        verify(bookingRepository).save(savedCaptor.capture());
        Booking saved = savedCaptor.getValue();
        assertThat(saved.getSecurityDepositAmount()).isEqualByComparingTo("20000");
        assertThat(saved.getMonthlyRent()).isEqualByComparingTo("10000");

        // Mutate live listing after booking is created
        l.setDeposit(new BigDecimal("6000"));
        l.setRent(new BigDecimal("6000"));
        l.setTitle("Edited Title");

        BookingMapper realMapper = new com.anush.hamrospace.booking.mapper.BookingMapperImpl();
        org.springframework.test.util.ReflectionTestUtils.setField(
                realMapper, "mapStructMapperHelper",
                new com.anush.hamrospace.common.mapper.MapStructMapperHelper());
        BookingDetailedResponse mapped = realMapper.toDetailedResponse(saved);
        assertThat(mapped.securityDepositAmount()).isEqualByComparingTo("20000");
        assertThat(mapped.monthlyRent()).isEqualByComparingTo("10000");
    }

    private static User user(UUID id) {
        User user = new User();
        user.setId(id);
        user.setEmail(id + "@example.com");
        user.setRole(UserRole.USER);
        user.setStatus(UserStatus.ACTIVE);
        return user;
    }

    private static void authenticate(UUID userId) {
        UserPrincipal principal = new UserPrincipal(
                userId, userId + "@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
