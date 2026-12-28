package com.anush.hamrospace.user.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;

import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.support.IntegrationTestBeans;
import com.anush.hamrospace.user.dto.request.ProfileRequest;
import com.anush.hamrospace.user.dto.response.UserProfileDetailedResponse;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.AddressType;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

/**
 * M2: addressType sent to PATCH /v1/profile/me is persisted and returned by
 * GET /v1/profile/me, verified against a real PostgreSQL database.
 */
@SpringBootTest
@ActiveProfiles("it")
@Import(IntegrationTestBeans.class)
class ProfileAddressTypeIntegrationTest {

    @Autowired
    private ProfileService profileService;
    @Autowired
    private UserRepository userRepository;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void addressTypeIsPersistedAndReturned() {
        User user = saveUser();
        authenticate(user);

        ProfileRequest request = new ProfileRequest(
                "Test User", null, null, null, null, AddressType.WORK, null, null, null, null, null);
        UserProfileDetailedResponse updated = profileService.updateMyProfile(request);
        assertThat(updated.addressType()).isEqualTo(AddressType.WORK);

        UserProfileDetailedResponse reloaded = profileService.getMyProfile();
        assertThat(reloaded.addressType()).isEqualTo(AddressType.WORK);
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
}
