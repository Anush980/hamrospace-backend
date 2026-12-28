package com.anush.hamrospace.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.repository.BookingRepository;
import com.anush.hamrospace.common.enums.PaymentMethod;
import com.anush.hamrospace.common.enums.SubmissionSource;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.payment.dto.request.PaymentInitiateRequest;
import com.anush.hamrospace.payment.enums.PaymentGatewayType;
import com.anush.hamrospace.payment.event.BookingPaymentCompletedEvent;
import com.anush.hamrospace.support.IntegrationTestBeans;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

/**
 * M10: an expired payment window persists booking status EXPIRED even though
 * payment initiation throws a conflict and rolls back. Also covers M8: the
 * AFTER_COMMIT payment notification is persisted.
 */
@SpringBootTest
@ActiveProfiles("it")
@Import(IntegrationTestBeans.class)
class PaymentExpiryIntegrationTest {

    @Autowired
    private PaymentService paymentService;
    @Autowired
    private BookingRepository bookingRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ListingRepository listingRepository;
    @Autowired
    private ListingTypeRepository listingTypeRepository;
    @Autowired
    private ApplicationEventPublisher eventPublisher;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void expiredPaymentWindowPersistsExpiredBookingStatus() {
        User host = saveUser();
        User guest = saveUser();
        Listing listing = saveListing(host);
        Booking booking = saveBooking(listing, guest, BookingStatus.ACCEPTED, BookingFeeStatus.PENDING);
        booking.setPaymentDueAt(Instant.now().minus(1, ChronoUnit.HOURS));
        booking.setPaymentMethod(PaymentMethod.KHALTI);
        booking.setBookingFeeAmount(new BigDecimal("50.00"));
        booking = bookingRepository.save(booking);

        authenticate(guest);
        UUID bookingId = booking.getId();

        assertThatThrownBy(() -> paymentService.initiateBookingFeePayment(bookingId,
                new PaymentInitiateRequest(PaymentGatewayType.KHALTI)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("expired");

        Booking reloaded = bookingRepository.findById(bookingId).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(BookingStatus.EXPIRED);
    }

    @Test
    void paymentCompletedNotificationIsPersistedAfterCommit() {
        User host = saveUser();
        User guest = saveUser();
        Listing listing = saveListing(host);
        Booking booking = saveBooking(listing, guest, BookingStatus.PAID, BookingFeeStatus.PAID);
        UUID bookingId = booking.getId();

        BookingPaymentCompletedEvent event = new BookingPaymentCompletedEvent(
                UUID.randomUUID(), bookingId, guest.getId(), guest.getEmail(), "Guest",
                listing.getTitle(), booking.getMoveInDate(), new BigDecimal("50.00"), "NPR",
                PaymentGatewayType.KHALTI, "ref-123", Instant.now());

        TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
        transactionTemplate.executeWithoutResult(status -> eventPublisher.publishEvent(event));

        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from notifications where reference_id = ? and type = 'BOOKING_CONFIRMED'",
                Integer.class, bookingId);
        assertThat(count).isNotNull().isGreaterThanOrEqualTo(1);
    }

    private void authenticate(User user) {
        UserPrincipal principal = new UserPrincipal(
                user.getId(), user.getEmail(), user.getRole(), user.getStatus());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private User saveUser() {
        String suffix = UUID.randomUUID().toString();
        User user = new User();
        user.setEmail("it-" + suffix + "@hamrospace.test");
        user.setPassword("not-a-real-hash");
        user.setRole(UserRole.USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);
        return userRepository.save(user);
    }

    private Listing saveListing(User host) {
        String suffix = UUID.randomUUID().toString();
        ListingType type = new ListingType();
        type.setCode("IT_" + suffix.substring(0, 8).toUpperCase());
        type.setName("Integration Type");
        type.setAllowedPurposes(new LinkedHashSet<>(List.of(ListingPurpose.FOR_RENT)));
        type = listingTypeRepository.save(type);

        Listing listing = new Listing();
        listing.setHost(host);
        listing.setTitle("Integration listing");
        listing.setSlug("it-listing-" + suffix);
        listing.setDescription("Listing for payment tests");
        listing.setSubmissionSource(SubmissionSource.HOST_DIRECT);
        listing.setName("Integration Host");
        listing.setPhoneNumber("+977-9800000000");
        listing.setRent(new BigDecimal("15000"));
        listing.setAddress("Kathmandu");
        listing.setCoordinates(new GeometryFactory(new PrecisionModel(), 4326)
                .createPoint(new Coordinate(85.3240, 27.7172)));
        listing.setStatus(ListingStatus.ACTIVE);
        listing.setPricingType(PricingType.PER_MONTH);
        listing.setBookingMode(BookingMode.DIRECT);
        listing.setNegotiable(false);
        listing.setVerified(true);
        listing.setListingType(type);
        listing.setPurpose(ListingPurpose.FOR_RENT);
        listing.setAvailable(true);
        listing.setActive(true);
        return listingRepository.save(listing);
    }

    private Booking saveBooking(Listing listing, User guest, BookingStatus status, BookingFeeStatus feeStatus) {
        Booking booking = new Booking();
        booking.setListing(listing);
        booking.setGuest(guest);
        booking.setNumberOfGuests(1);
        booking.setMoveInDate(Instant.now().plus(5, ChronoUnit.DAYS));
        booking.setPricingType(PricingType.PER_MONTH);
        booking.setMonthlyRent(listing.getRent());
        booking.setTotalPrice(listing.getRent());
        booking.setBookingFeeAmount(BigDecimal.ZERO);
        booking.setPlatformFeeAmount(BigDecimal.ZERO);
        booking.setOwnerCreditAmount(BigDecimal.ZERO);
        booking.setAmountDueAtCheckIn(listing.getRent());
        booking.setNumberOfNights(1);
        booking.setHouseRulesAccepted(true);
        booking.setBookingFeeStatus(feeStatus);
        booking.setStatus(status);
        booking.setPaymentMethod(PaymentMethod.KHALTI);
        return bookingRepository.save(booking);
    }
}
