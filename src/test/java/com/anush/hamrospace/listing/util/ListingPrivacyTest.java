package com.anush.hamrospace.listing.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;

class ListingPrivacyTest {

    private static final UUID HOST_ID = UUID.randomUUID();
    private static final UUID GUEST_ID = UUID.randomUUID();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void guestSeesOnlyAreaInsteadOfExactAddress() {
        authenticate(GUEST_ID);
        Listing listing = listing();

        assertThat(ListingPrivacy.address(listing)).isEqualTo("Thamel");
    }

    @Test
    void hostSeesExactAddress() {
        authenticate(HOST_ID);
        Listing listing = listing();

        assertThat(ListingPrivacy.address(listing)).isEqualTo("House 9, Thamel, Kathmandu");
    }

    @Test
    void anonymousUserDoesNotSeeExactAddress() {
        Listing listing = listing();

        assertThat(ListingPrivacy.address(listing)).isEqualTo("Thamel");
    }

    @Test
    void derivesAreaFromAddressWhenAreaIsMissing() {
        assertThat(ListingPrivacy.areaFromAddress("House 9, Thamel, Kathmandu")).isEqualTo("Kathmandu");
    }

    private static Listing listing() {
        User host = new User();
        host.setId(HOST_ID);

        Listing listing = new Listing();
        listing.setHost(host);
        listing.setAddress("House 9, Thamel, Kathmandu");
        listing.setArea("Thamel");
        return listing;
    }

    private static void authenticate(UUID userId) {
        UserPrincipal principal = new UserPrincipal(
                userId, userId + "@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
