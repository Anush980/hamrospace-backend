package com.anush.hamrospace.listing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import com.anush.hamrospace.common.enums.SubmissionSource;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.dto.request.ListingCreateRequest;
import com.anush.hamrospace.listing.dto.response.ListingDetailedResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingType;
import com.anush.hamrospace.listing.enums.BookingMode;
import com.anush.hamrospace.listing.enums.ListingPurpose;
import com.anush.hamrospace.listing.enums.PricingType;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.repository.ListingTypeRepository;
import com.anush.hamrospace.support.IntegrationTestBeans;
import com.anush.hamrospace.user.entity.Profile;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

@SpringBootTest
@ActiveProfiles("it")
@Import(IntegrationTestBeans.class)
class ListingIdempotencyIntegrationTest {

    @Autowired private ListingService listingService;
    @Autowired private UserRepository userRepository;
    @Autowired private ListingRepository listingRepository;
    @Autowired private ListingTypeRepository listingTypeRepository;

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void retryWithSameKeyReturnsOriginalListingAndDifferentBodyConflicts() {
        User host = saveHost();
        ListingType type = saveType();
        String key = UUID.randomUUID().toString();
        ListingCreateRequest request = request(type, "Original title");

        ListingDetailedResponse first = asUser(host, () -> listingService.createListing(request, key));
        ListingDetailedResponse retry = asUser(host, () -> listingService.createListing(request, key));

        assertThat(retry.id()).isEqualTo(first.id());
        assertThat(hostListingCount(host)).isEqualTo(1);
        assertThat(first.idempotencyKey()).isEqualTo(key);

        assertThatThrownBy(() -> asUser(host,
                () -> listingService.createListing(request(type, "Changed title"), key)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("different request");
        assertThat(hostListingCount(host)).isEqualTo(1);
    }

    @Test
    void lostResponseRetryWithSameKeyReusesCreatedListing() {
        User host = saveHost();
        ListingType type = saveType();
        String key = UUID.randomUUID().toString();
        ListingCreateRequest request = request(type, "Lost response");

        ListingDetailedResponse serverCreated = asUser(host, () -> listingService.createListing(request, key));
        // Simulate the client never receiving that response and retrying the same submission.
        ListingDetailedResponse retried = asUser(host, () -> listingService.createListing(request, key));

        assertThat(retried.id()).isEqualTo(serverCreated.id());
        assertThat(hostListingCount(host)).isEqualTo(1);
    }

    @Test
    void concurrentRequestsWithSameKeyCreateOnlyOneListingAndBothReturnIt() throws Exception {
        User host = saveHost();
        ListingType type = saveType();
        String key = UUID.randomUUID().toString();
        ListingCreateRequest request = request(type, "Concurrent listing");
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Object> task = () -> {
                authenticate(host);
                try {
                    barrier.await(10, TimeUnit.SECONDS);
                    return listingService.createListing(request, key);
                } catch (Exception e) {
                    return e;
                } finally {
                    SecurityContextHolder.clearContext();
                }
            };
            List<Future<Object>> futures = pool.invokeAll(List.of(task, task), 60, TimeUnit.SECONDS);
            List<Object> outcomes = new ArrayList<>();
            for (Future<Object> f : futures) outcomes.add(f.get());

            assertThat(outcomes).allSatisfy(o ->
                    assertThat(o).isInstanceOf(ListingDetailedResponse.class));
            List<UUID> ids = outcomes.stream().map(o -> ((ListingDetailedResponse) o).id()).toList();
            assertThat(ids.get(0)).isEqualTo(ids.get(1));
            assertThat(hostListingCount(host)).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void deletedListingForIdempotencyKeyIsNotRecreatedOrReturned() {
        User host = saveHost();
        ListingType type = saveType();
        String key = UUID.randomUUID().toString();
        ListingCreateRequest request = request(type, "To be deleted");

        ListingDetailedResponse created = asUser(host, () -> listingService.createListing(request, key));
        Listing listing = listingRepository.findById(created.id()).orElseThrow();
        listing.setDeletedAt(java.time.Instant.now());
        listingRepository.save(listing);

        assertThatThrownBy(() -> asUser(host, () -> listingService.createListing(request, key)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("deleted");
        assertThat(hostListingCount(host)).isZero();
    }

    @Test
    void differentHostCanUseSameIdempotencyKeyAndMissingKeyRemainsOptional() {
        User hostA = saveHost();
        User hostB = saveHost();
        ListingType type = saveType();
        String key = UUID.randomUUID().toString();
        ListingCreateRequest request = request(type, "Shared key");

        ListingDetailedResponse a = asUser(hostA, () -> listingService.createListing(request, key));
        ListingDetailedResponse b = asUser(hostB, () -> listingService.createListing(request, key));
        assertThat(a.id()).isNotEqualTo(b.id());

        ListingDetailedResponse noKey1 = asUser(hostA, () -> listingService.createListing(request(type, "No key")));
        ListingDetailedResponse noKey2 = asUser(hostA, () -> listingService.createListing(request(type, "No key")));
        assertThat(noKey1.id()).isNotEqualTo(noKey2.id());
    }

    private long hostListingCount(User host) {
        return listingRepository.findByHostIdAndDeletedAtIsNull(host.getId(),
                org.springframework.data.domain.PageRequest.of(0, 50)).getTotalElements();
    }

    private ListingCreateRequest request(ListingType type, String title) {
        return new ListingCreateRequest(
                title,
                "Description for " + title,
                null,
                new BigDecimal("15000"),
                null,
                "Kathmandu",
                "Baneshwor",
                27.7172,
                85.3240,
                PricingType.PER_MONTH,
                BookingMode.DIRECT,
                false,
                type.getId(),
                ListingPurpose.FOR_RENT,
                java.util.Map.of(),
                null,
                1,
                List.of(),
                false,
                null,
                java.util.Set.of());
    }

    private User saveHost() {
        String suffix = UUID.randomUUID().toString();
        User user = new User();
        user.setEmail("idem-" + suffix + "@hamrospace.test");
        user.setPassword("not-a-real-hash");
        user.setRole(UserRole.USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setEmailVerified(true);
        Profile profile = new Profile();
        profile.setFullName("Idempotency Host");
        profile.setPhoneNumber("+977-9800000000");
        user.setProfile(profile);
        return userRepository.save(user);
    }

    private ListingType saveType() {
        String suffix = UUID.randomUUID().toString();
        ListingType type = new ListingType();
        type.setCode("IDEM_" + suffix.substring(0, 8).toUpperCase());
        type.setName("Idempotency Type");
        type.setAllowedPurposes(new java.util.LinkedHashSet<>(List.of(ListingPurpose.FOR_RENT)));
        return listingTypeRepository.save(type);
    }

    private <T> T asUser(User user, Callable<T> action) {
        authenticate(user);
        try {
            return action.call();
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException(e);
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
}
