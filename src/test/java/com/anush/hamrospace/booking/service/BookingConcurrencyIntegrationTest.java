package com.anush.hamrospace.booking.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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

import com.anush.hamrospace.booking.dto.request.BookingCreateRequest;
import com.anush.hamrospace.booking.dto.response.BookingDetailedResponse;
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
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;
import com.anush.hamrospace.support.IntegrationTestBeans;


/**
 * H8: double-booking protection verified against a real PostgreSQL database
 * (pessimistic row lock + secured-status check). Requires a reachable
 * `hamrospace_test` database; see src/test/resources/application-it.yml.
 */
@SpringBootTest
@ActiveProfiles("it")
@Import(IntegrationTestBeans.class)
class BookingConcurrencyIntegrationTest {

    @Autowired
    private BookingService bookingService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ListingRepository listingRepository;
    @Autowired
    private ListingTypeRepository listingTypeRepository;


    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void secondBookingForListingConfirmedByAnotherGuestIsRejected() {
        User host = saveUser();
        Listing listing = saveListing(host);
        User guestOne = saveUser();
        User guestTwo = saveUser();

        BookingDetailedResponse first = asUser(guestOne, () -> bookingService.createBooking(request(listing)));
        assertThat(first).isNotNull();

        asUser(guestTwo, () -> {
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> bookingService.createBooking(request(listing)))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("already reserved");
            return null;
        });
    }

    @Test
    void concurrentBookingsForSameListingOnlyAllowOneWinner() throws Exception {
        User host = saveUser();
        Listing listing = saveListing(host);
        User guestOne = saveUser();
        User guestTwo = saveUser();

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Object> taskOne = concurrentBooking(guestOne, listing, barrier);
            Callable<Object> taskTwo = concurrentBooking(guestTwo, listing, barrier);
            List<Future<Object>> futures = pool.invokeAll(List.of(taskOne, taskTwo), 60, TimeUnit.SECONDS);

            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                outcomes.add(future.get());
            }

            long successes = outcomes.stream().filter(o -> o instanceof BookingDetailedResponse).count();
            long conflicts = outcomes.stream()
                    .filter(o -> o instanceof ConflictException)
                    .count();

            assertThat(successes).as("exactly one booking should win, outcomes=%s", outcomes).isEqualTo(1);
            assertThat(conflicts).as("the losing request should hit a conflict, outcomes=%s", outcomes).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentAcceptsOfTwoRequestBookingsOnlyAllowOneWinner() throws Exception {
        User host = saveUser();
        Listing listing = saveListing(host, BookingMode.REQUEST);
        User guestOne = saveUser();
        User guestTwo = saveUser();

        BookingDetailedResponse bookingOne = asUser(guestOne, () -> bookingService.createBooking(request(listing)));
        BookingDetailedResponse bookingTwo = asUser(guestTwo, () -> bookingService.createBooking(request(listing)));
        assertThat(bookingOne.status()).isEqualTo(com.anush.hamrospace.booking.enums.BookingStatus.REQUESTED);
        assertThat(bookingTwo.status()).isEqualTo(com.anush.hamrospace.booking.enums.BookingStatus.REQUESTED);

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Object> taskOne = concurrentAccept(host, bookingOne.id(), barrier);
            Callable<Object> taskTwo = concurrentAccept(host, bookingTwo.id(), barrier);
            List<Future<Object>> futures = pool.invokeAll(List.of(taskOne, taskTwo), 60, TimeUnit.SECONDS);

            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> future : futures) {
                outcomes.add(future.get());
            }

            long successes = outcomes.stream()
                    .filter(o -> o instanceof BookingDetailedResponse).count();
            long conflicts = outcomes.stream().filter(o -> o instanceof ConflictException).count();
            assertThat(successes).as("exactly one accept should win, outcomes=%s", outcomes).isEqualTo(1);
            assertThat(conflicts).as("the losing accept should conflict, outcomes=%s", outcomes).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    private Callable<Object> concurrentAccept(User host, UUID bookingId, CyclicBarrier barrier) {
        return () -> {
            authenticate(host);
            try {
                barrier.await(10, TimeUnit.SECONDS);
                return bookingService.acceptBooking(bookingId);
            } catch (ConflictException ex) {
                return ex;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
    }

    private Callable<Object> concurrentBooking(User guest, Listing listing, CyclicBarrier barrier) {
        return () -> {
            authenticate(guest);
            try {
                barrier.await(10, TimeUnit.SECONDS);
                return bookingService.createBooking(request(listing));
            } catch (ConflictException ex) {
                return ex;
            } finally {
                SecurityContextHolder.clearContext();
            }
        };
    }

    private BookingCreateRequest request(Listing listing) {
        return new BookingCreateRequest(
                listing.getId(),
                Instant.now().plus(1, ChronoUnit.DAYS),
                1,
                null,
                1,
                null,
                com.anush.hamrospace.common.enums.PaymentMethod.CASH,
                null);
    }

    private <T> T asUser(User user, Callable<T> action) {
        authenticate(user);
        try {
            return action.call();
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        } finally {
            SecurityContextHolder.clearContext();
        }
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
        return saveListing(host, BookingMode.DIRECT);
    }

    private Listing saveListing(User host, BookingMode bookingMode) {
        String suffix = UUID.randomUUID().toString();
        ListingType type = new ListingType();
        type.setCode("IT_" + suffix.substring(0, 8).toUpperCase());
        type.setName("Integration Type");
        type.setAllowedPurposes(new java.util.LinkedHashSet<>(List.of(ListingPurpose.FOR_RENT)));
        type = listingTypeRepository.save(type);

        Listing listing = new Listing();
        listing.setHost(host);
        listing.setTitle("Integration listing");
        listing.setSlug("it-listing-" + suffix);
        listing.setDescription("Listing for booking concurrency tests");
        listing.setSubmissionSource(SubmissionSource.HOST_DIRECT);
        listing.setName("Integration Host");
        listing.setPhoneNumber("+977-9800000000");
        listing.setRent(new BigDecimal("15000"));
        listing.setAddress("Kathmandu");
        listing.setCoordinates(new GeometryFactory(new PrecisionModel(), 4326)
                .createPoint(new Coordinate(85.3240, 27.7172)));
        listing.setStatus(ListingStatus.ACTIVE);
        listing.setPricingType(PricingType.PER_MONTH);
        listing.setBookingMode(bookingMode);
        listing.setNegotiable(false);
        listing.setVerified(true);
        listing.setListingType(type);
        listing.setPurpose(ListingPurpose.FOR_RENT);
        listing.setAvailable(true);
        listing.setActive(true);
        return listingRepository.save(listing);
    }
}
