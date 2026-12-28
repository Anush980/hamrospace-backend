package com.anush.hamrospace.review.service;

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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.context.annotation.Import;

import com.anush.hamrospace.admin.service.AdminReviewService;
import com.anush.hamrospace.booking.dto.response.BookingDetailedResponse;
import com.anush.hamrospace.booking.entity.Booking;
import com.anush.hamrospace.booking.enums.BookingFeeStatus;
import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.repository.BookingRepository;
import com.anush.hamrospace.booking.service.BookingService;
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
import com.anush.hamrospace.review.dto.request.ReviewCreateRequest;
import com.anush.hamrospace.review.dto.request.ReviewImagePresignRequest;
import com.anush.hamrospace.review.dto.response.ReviewResponse;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;
import com.anush.hamrospace.support.IntegrationTestBeans;


/**
 * H9: once an admin removes a review, the booking can never be reviewed again
 * (POST review and the review-image presign flow both return 409, and
 * canReview is false), verified against a real PostgreSQL database.
 */
@SpringBootTest
@ActiveProfiles("it")
@Import(IntegrationTestBeans.class)
class ReviewRemovalIntegrationTest {

    @Autowired
    private ReviewService reviewService;
    @Autowired
    private ReviewImageService reviewImageService;
    @Autowired
    private AdminReviewService adminReviewService;
    @Autowired
    private BookingService bookingService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ListingRepository listingRepository;
    @Autowired
    private ListingTypeRepository listingTypeRepository;
    @Autowired
    private BookingRepository bookingRepository;


    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void adminRemovedReviewCannotBeRecreatedAndBookingIsNotReviewable() {
        User host = saveUser(UserRole.USER);
        User guest = saveUser(UserRole.USER);
        User admin = saveUser(UserRole.ADMIN);
        Listing listing = saveListing(host);
        Booking booking = saveCompletedBooking(listing, guest);

        authenticate(guest);
        ReviewResponse created = reviewService.createReview(
                new ReviewCreateRequest(booking.getId(), listing.getId(), 5, "Great place"));

        authenticate(admin);
        adminReviewService.remove(created.id());

        authenticate(guest);
        BookingDetailedResponse detail = bookingService.getBookingById(booking.getId());
        assertThat(detail.canReview()).isFalse();
        assertThat(detail.reviewId()).isNull();

        assertThatThrownBy(() -> reviewService.createReview(
                new ReviewCreateRequest(booking.getId(), listing.getId(), 4, "Trying again")))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");

        ReviewImagePresignRequest presignRequest = new ReviewImagePresignRequest(List.of(
                new ReviewImagePresignRequest.FileItem("a.jpg", "image/jpeg", 1024L)));
        assertThatThrownBy(() -> reviewImageService.generatePresignUrls(booking.getId(), presignRequest))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("already exists");
    }

    private void authenticate(User user) {
        UserPrincipal principal = new UserPrincipal(
                user.getId(), user.getEmail(), user.getRole(), user.getStatus());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    private User saveUser(UserRole role) {
        String suffix = UUID.randomUUID().toString();
        User user = new User();
        user.setEmail("it-" + suffix + "@hamrospace.test");
        user.setPassword("not-a-real-hash");
        user.setRole(role);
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
        listing.setDescription("Listing for review removal tests");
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

    private Booking saveCompletedBooking(Listing listing, User guest) {
        Booking booking = new Booking();
        booking.setListing(listing);
        booking.setGuest(guest);
        booking.setNumberOfGuests(1);
        booking.setMoveInDate(Instant.now().minus(10, ChronoUnit.DAYS));
        booking.setPricingType(PricingType.PER_MONTH);
        booking.setMonthlyRent(listing.getRent());
        booking.setTotalPrice(listing.getRent());
        booking.setBookingFeeAmount(BigDecimal.ZERO);
        booking.setPlatformFeeAmount(BigDecimal.ZERO);
        booking.setOwnerCreditAmount(BigDecimal.ZERO);
        booking.setAmountDueAtCheckIn(listing.getRent());
        booking.setNumberOfNights(1);
        booking.setHouseRulesAccepted(true);
        booking.setBookingFeeStatus(BookingFeeStatus.PAID);
        booking.setStatus(BookingStatus.COMPLETED);
        booking.setPaymentMethod(PaymentMethod.CASH);
        return bookingRepository.save(booking);
    }
}
