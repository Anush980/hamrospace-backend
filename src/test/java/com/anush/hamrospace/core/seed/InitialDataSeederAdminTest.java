package com.anush.hamrospace.core.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.repository.UserRepository;

class InitialDataSeederAdminTest {

    private SeedProperties props;
    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private InitialDataSeeder seeder;

    @BeforeEach
    void setUp() {
        props = new SeedProperties();
        props.getAdmin().setEmail("Admin@Example.com");
        props.getAdmin().setPassword("super-secret");
        props.setAmenities(List.of());
        props.setListingTypes(List.of());
        props.setSpecifications(List.of());
        props.setTypeSpecLinks(List.of());
        props.setTypeAmenityLinks(List.of());

        userRepository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);

        seeder = new InitialDataSeeder(
                props,
                userRepository,
                mock(ReferenceDataSeeder.class),
                passwordEncoder);
    }

    @Test
    void seedsAdminWhenNoneExists() {
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(0L);
        when(userRepository.existsByEmail("admin@example.com")).thenReturn(false);
        when(passwordEncoder.encode("super-secret")).thenReturn("encoded");

        seeder.run(null);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getEmail()).isEqualTo("admin@example.com");
        assertThat(saved.getPassword()).isEqualTo("encoded");
        assertThat(saved.getRole()).isEqualTo(UserRole.ADMIN);
    }

    @Test
    void neverOverwritesExistingAdminPasswordEvenWhenCredentialsMissing() {
        props.getAdmin().setEmail("");
        props.getAdmin().setPassword("");
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(1L);

        seeder.run(null);

        verify(userRepository, never()).save(any());
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void failsWithClearMessageWhenEmailMissingAndNoAdminExists() {
        props.getAdmin().setEmail(" ");
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(0L);

        assertThatThrownBy(() -> seeder.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_SEED_ADMIN_EMAIL");
        verify(userRepository, never()).save(any());
    }

    @Test
    void failsWithClearMessageWhenPasswordMissingAndNoAdminExists() {
        props.getAdmin().setPassword(" ");
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(0L);

        assertThatThrownBy(() -> seeder.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("APP_SEED_ADMIN_PASSWORD");
        verify(userRepository, never()).save(any());
    }

    @Test
    void failsWhenConfiguredEmailBelongsToNonAdminUser() {
        when(userRepository.countByRole(UserRole.ADMIN)).thenReturn(0L);
        when(userRepository.existsByEmail("admin@example.com")).thenReturn(true);

        assertThatThrownBy(() -> seeder.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("non-admin");
    }
}
