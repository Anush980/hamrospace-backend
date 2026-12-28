package com.anush.hamrospace.core.seed;

import java.time.Instant;
import java.util.Locale;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.user.entity.Profile;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.PreferredLanguage;
import com.anush.hamrospace.user.enums.SubscriptionType;
import com.anush.hamrospace.user.enums.UiTheme;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Base (prod) seeder: seeds the baseline admin and shared reference data from YAML.
 * No fake/demo users or listings. Controlled by {@code app.seed.base.enabled}.
 */
@Slf4j
@Component
@Order(10)
@ConditionalOnProperty(prefix = "app.seed.base", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class InitialDataSeeder implements ApplicationRunner {

    private final SeedProperties props;
    private final UserRepository userRepository;
    private final ReferenceDataSeeder referenceDataSeeder;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        log.info("InitialDataSeeder (base) enabled (overwrite={})", props.isOverwrite());
        referenceDataSeeder.seed();
        seedAdmin();
        log.info("InitialDataSeeder complete.");
    }

    private void seedAdmin() {
        SeedProperties.Admin admin = props.getAdmin();
        String email = admin.getEmail() == null ? "" : admin.getEmail().trim().toLowerCase(Locale.ROOT);

        // Never overwrite an existing admin or create a duplicate admin account.
        if (userRepository.countByRole(UserRole.ADMIN) > 0) {
            log.info("Admin seed skipped (an admin account already exists)");
            return;
        }
        if (!email.isBlank() && userRepository.existsByEmail(email)) {
            throw new IllegalStateException("Cannot seed admin: email '" + email
                    + "' is already used by an existing non-admin user");
        }
        if (email.isBlank()) {
            throw new IllegalStateException(
                    "app.seed.admin.email must be set (APP_SEED_ADMIN_EMAIL) when seeding is enabled and no admin exists");
        }
        String password = admin.getPassword();
        if (password == null || password.isBlank()) {
            throw new IllegalStateException(
                    "app.seed.admin.password must be set (APP_SEED_ADMIN_PASSWORD) when seeding is enabled and no admin exists");
        }

        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(password));
        user.setRole(UserRole.ADMIN);
        user.setStatus(UserStatus.ACTIVE);
        user.setSubscriptionType(SubscriptionType.PAID);
        user.setEmailVerified(true);
        user.setEmailVerifiedAt(Instant.now());
        user.setTermsAcceptedAt(Instant.now());

        Profile profile = new Profile();
        profile.setFullName(admin.getName() == null || admin.getName().isBlank() ? "HamroSpace Admin" : admin.getName().trim());
        if (admin.getPhone() != null && !admin.getPhone().isBlank()) {
            profile.setPhoneNumber(admin.getPhone().trim());
        }
        profile.setBio("Platform administrator.");
        profile.setPreferredLanguage(PreferredLanguage.ENGLISH);
        profile.setUiTheme(UiTheme.SYSTEM);
        user.setProfile(profile);

        userRepository.save(user);
        log.info("Seeded admin account: {}", email);
    }
}
