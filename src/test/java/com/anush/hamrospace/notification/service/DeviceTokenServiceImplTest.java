package com.anush.hamrospace.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.notification.dto.request.DeviceTokenRegisterRequest;
import com.anush.hamrospace.notification.entity.DeviceToken;
import com.anush.hamrospace.notification.repository.DeviceTokenRepository;
import com.anush.hamrospace.notification.service.impl.DeviceTokenServiceImpl;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class DeviceTokenServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();

    @Mock
    private DeviceTokenRepository deviceTokenRepository;
    @Mock
    private UserRepository userRepository;

    private DeviceTokenServiceImpl service;

    @BeforeEach
    void setUp() {
        UserPrincipal principal = new UserPrincipal(USER_ID, "user@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
        service = new DeviceTokenServiceImpl(deviceTokenRepository, userRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void registerCreatesNewToken() {
        User user = new User();
        user.setId(USER_ID);
        when(userRepository.findByIdAndDeletedAtIsNull(USER_ID)).thenReturn(Optional.of(user));
        when(deviceTokenRepository.findByTokenAndDeletedAtIsNull("tok-1")).thenReturn(Optional.empty());
        when(deviceTokenRepository.save(any(DeviceToken.class))).thenAnswer(inv -> inv.getArgument(0));

        service.register(new DeviceTokenRegisterRequest("tok-1", "android"));

        ArgumentCaptor<DeviceToken> captor = ArgumentCaptor.forClass(DeviceToken.class);
        verify(deviceTokenRepository).save(captor.capture());
        DeviceToken saved = captor.getValue();
        assertThat(saved.getUser()).isSameAs(user);
        assertThat(saved.getToken()).isEqualTo("tok-1");
        assertThat(saved.getPlatform()).isEqualTo("ANDROID");
        assertThat(saved.isActive()).isTrue();
        assertThat(saved.getLastSeenAt()).isNotNull();
    }

    @Test
    void unregisterMarksTokenInactive() {
        User user = new User();
        user.setId(USER_ID);
        DeviceToken token = new DeviceToken();
        token.setUser(user);
        token.setToken("tok-1");
        token.setActive(true);
        when(deviceTokenRepository.findByTokenAndDeletedAtIsNull("tok-1")).thenReturn(Optional.of(token));

        service.unregister("tok-1");

        assertThat(token.isActive()).isFalse();
        assertThat(token.getDeletedAt()).isNotNull();
        verify(deviceTokenRepository).save(token);
    }

    @Test
    void unregisterRejectsOtherUsersToken() {
        User other = new User();
        other.setId(UUID.randomUUID());
        DeviceToken token = new DeviceToken();
        token.setUser(other);
        token.setToken("tok-1");
        when(deviceTokenRepository.findByTokenAndDeletedAtIsNull("tok-1")).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.unregister("tok-1"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
