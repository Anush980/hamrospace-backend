package com.anush.hamrospace.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.notification.dto.request.PromotionalNotificationRequest;
import com.anush.hamrospace.notification.dto.response.NotificationResponse;
import com.anush.hamrospace.notification.entity.Notification;
import com.anush.hamrospace.notification.enums.NotificationAudience;
import com.anush.hamrospace.notification.enums.NotificationCategory;
import com.anush.hamrospace.notification.enums.NotificationStatus;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.push.PushNotificationSender;
import com.anush.hamrospace.notification.repository.DeviceTokenRepository;
import com.anush.hamrospace.notification.repository.NotificationRepository;
import com.anush.hamrospace.notification.service.impl.NotificationServiceImpl;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final UUID OTHER_USER_ID = UUID.randomUUID();
    private static final UUID NOTIFICATION_ID = UUID.randomUUID();

    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private DeviceTokenRepository deviceTokenRepository;
    @Mock
    private PushNotificationSender pushNotificationSender;

    private NotificationServiceImpl service;

    @BeforeEach
    void setUp() {
        authenticate(USER_ID);
        org.mockito.Mockito.lenient().when(pushNotificationSender.isEnabled()).thenReturn(false);
        service = new NotificationServiceImpl(notificationRepository, userRepository, deviceTokenRepository, pushNotificationSender);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void notifyUserCreatesImmediateImportantNotification() {
        User recipient = new User();
        recipient.setId(USER_ID);
        when(userRepository.findByIdAndDeletedAtIsNull(USER_ID)).thenReturn(Optional.of(recipient));

        service.notifyUser(USER_ID, NotificationType.BOOKING_CONFIRMED, "Booking confirmed",
                "Your booking was confirmed.", "BOOKING", NOTIFICATION_ID);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepository).save(captor.capture());
        Notification saved = captor.getValue();
        assertThat(saved.getRecipient()).isSameAs(recipient);
        assertThat(saved.getCategory()).isEqualTo(NotificationCategory.IMPORTANT);
        assertThat(saved.getType()).isEqualTo(NotificationType.BOOKING_CONFIRMED);
        assertThat(saved.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(saved.getSentAt()).isNotNull();
        assertThat(saved.getReferenceType()).isEqualTo("BOOKING");
        assertThat(saved.getReferenceId()).isEqualTo(NOTIFICATION_ID);
        assertThat(saved.isRead()).isFalse();
    }

    @Test
    void createPromotionalSendsImmediatelyToAllActiveUsers() {
        User a = new User();
        a.setId(USER_ID);
        User b = new User();
        b.setId(OTHER_USER_ID);
        when(userRepository.findByStatusAndDeletedAtIsNull(UserStatus.ACTIVE)).thenReturn(List.of(a, b));

        PromotionalNotificationRequest request = new PromotionalNotificationRequest(
                "Sale", "Big promo", NotificationType.PROMOTION,
                PromotionalNotificationRequest.Audience.ALL_USERS, null, null);

        int count = service.createPromotional(request);

        assertThat(count).isEqualTo(2);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
        assertThat(captor.getValue()).allSatisfy(n -> {
            assertThat(n.getCategory()).isEqualTo(NotificationCategory.PROMOTIONAL);
            assertThat(n.getStatus()).isEqualTo(NotificationStatus.SENT);
            assertThat(n.getSentAt()).isNotNull();
            assertThat(n.getScheduledAt()).isNotNull();
        });
    }

    @Test
    void createPromotionalSchedulesForSingleUser() {
        User recipient = new User();
        recipient.setId(OTHER_USER_ID);
        when(userRepository.findByIdAndDeletedAtIsNull(OTHER_USER_ID)).thenReturn(Optional.of(recipient));

        Instant scheduledAt = Instant.now().plus(2, ChronoUnit.HOURS);
        PromotionalNotificationRequest request = new PromotionalNotificationRequest(
                "Reminder", "Scheduled promo", NotificationType.ANNOUNCEMENT,
                PromotionalNotificationRequest.Audience.SINGLE_USER, OTHER_USER_ID, scheduledAt);

        int count = service.createPromotional(request);

        assertThat(count).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Notification>> captor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository).saveAll(captor.capture());
        Notification saved = captor.getValue().get(0);
        assertThat(saved.getRecipient()).isSameAs(recipient);
        assertThat(saved.getStatus()).isEqualTo(NotificationStatus.SCHEDULED);
        assertThat(saved.getSentAt()).isNull();
        assertThat(saved.getScheduledAt()).isEqualTo(scheduledAt);
    }

    @Test
    void createPromotionalRejectsNonPromotionalType() {
        PromotionalNotificationRequest request = new PromotionalNotificationRequest(
                "Oops", "Wrong type", NotificationType.BOOKING_CONFIRMED,
                PromotionalNotificationRequest.Audience.ALL_USERS, null, null);

        assertThatThrownBy(() -> service.createPromotional(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("PROMOTION or ANNOUNCEMENT");
        verify(notificationRepository, never()).saveAll(any());
    }

    @Test
    void createPromotionalRejectsSingleUserWithoutRecipient() {
        PromotionalNotificationRequest request = new PromotionalNotificationRequest(
                "Promo", "Body", NotificationType.PROMOTION,
                PromotionalNotificationRequest.Audience.SINGLE_USER, null, null);

        assertThatThrownBy(() -> service.createPromotional(request))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("recipientId is required");
    }

    @Test
    void getMyNotificationsReturnsMappedInboxPage() {
        Notification notification = new Notification();
        notification.setId(NOTIFICATION_ID);
        notification.setCategory(NotificationCategory.IMPORTANT);
        notification.setType(NotificationType.BOOKING_CONFIRMED);
        notification.setTitle("Booking confirmed");
        notification.setMessage("Confirmed");
        notification.setStatus(NotificationStatus.SENT);
        notification.setRead(false);
        notification.setCreatedAt(Instant.now());
        notification.setSentAt(Instant.now());

        PaginationRequest request = new PaginationRequest();
        request.setPageNumber(0);
        request.setPageSize(10);

        when(notificationRepository.findInbox(eq(USER_ID), eq(NotificationCategory.IMPORTANT), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(notification)));

        PageResponse<NotificationResponse> response =
                service.getMyNotifications(NotificationCategory.IMPORTANT, request);

        assertThat(response.getContent()).hasSize(1);
        NotificationResponse item = response.getContent().get(0);
        assertThat(item.id()).isEqualTo(NOTIFICATION_ID);
        assertThat(item.category()).isEqualTo(NotificationCategory.IMPORTANT);
        assertThat(item.type()).isEqualTo(NotificationType.BOOKING_CONFIRMED);
        assertThat(item.read()).isFalse();
    }

    @Test
    void getUnreadCountReturnsCurrentUsersCount() {
        when(notificationRepository.countUnread(USER_ID)).thenReturn(3L);

        assertThat(service.getUnreadCount().unreadCount()).isEqualTo(3L);
    }

    @Test
    void markAsReadMarksOwnedNotification() {
        Notification notification = new Notification();
        notification.setId(NOTIFICATION_ID);
        notification.setStatus(NotificationStatus.SENT);
        notification.setRead(false);
        when(notificationRepository.findByIdAndRecipientIdAndDeletedAtIsNull(NOTIFICATION_ID, USER_ID))
                .thenReturn(Optional.of(notification));

        service.markAsRead(NOTIFICATION_ID);

        assertThat(notification.isRead()).isTrue();
        assertThat(notification.getReadAt()).isNotNull();
        verify(notificationRepository).save(notification);
    }

    @Test
    void markAsReadRejectsMissingNotification() {
        when(notificationRepository.findByIdAndRecipientIdAndDeletedAtIsNull(NOTIFICATION_ID, USER_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markAsRead(NOTIFICATION_ID))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void markAllAsReadDelegatesToRepository() {
        when(notificationRepository.markAllRead(eq(USER_ID), any(Instant.class))).thenReturn(4);

        service.markAllAsRead();

        verify(notificationRepository).markAllRead(eq(USER_ID), any(Instant.class));
    }

    @Test
    void dispatchDueNotificationsMarksDueRowsSent() {
        Notification due = new Notification();
        due.setStatus(NotificationStatus.SCHEDULED);
        due.setScheduledAt(Instant.now().minusSeconds(60));
        User recipient = new User();
        recipient.setId(OTHER_USER_ID);
        due.setRecipient(recipient);
        due.setCategory(NotificationCategory.PROMOTIONAL);
        due.setType(NotificationType.PROMOTION);
        due.setTitle("Promo");
        due.setMessage("Hi");

        when(notificationRepository.findDueScheduled(any(Instant.class), any(Pageable.class)))
                .thenReturn(List.of(due));

        int count = service.dispatchDueNotifications();

        assertThat(count).isEqualTo(1);
        assertThat(due.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(due.getSentAt()).isNotNull();
        verify(notificationRepository).saveAll(List.of(due));
    }

    @Test
    void notifyUserSendsPushWhenEnabled() {
        User recipient = new User();
        recipient.setId(USER_ID);
        when(userRepository.findByIdAndDeletedAtIsNull(USER_ID)).thenReturn(Optional.of(recipient));
        when(pushNotificationSender.isEnabled()).thenReturn(true);
        com.anush.hamrospace.notification.entity.DeviceToken token = new com.anush.hamrospace.notification.entity.DeviceToken();
        token.setToken("fcm-token-1");
        when(deviceTokenRepository.findByUserIdInAndActiveTrueAndDeletedAtIsNull(any()))
                .thenReturn(List.of(token));

        service.notifyUser(USER_ID, NotificationType.BOOKING_CONFIRMED, "Booking confirmed",
                "Your booking was confirmed.", "BOOKING", NOTIFICATION_ID);

        verify(pushNotificationSender).sendToTokens(eq(List.of("fcm-token-1")), any());
    }



    @Test
    void getPublicNotificationsDedupesBroadcastFanout() {
        Notification n1 = new Notification();
        n1.setCategory(NotificationCategory.PROMOTIONAL);
        n1.setType(NotificationType.PROMOTION);
        n1.setTitle("Promo");
        n1.setMessage("Hello");
        n1.setStatus(NotificationStatus.SENT);
        n1.setBroadcastId(NOTIFICATION_ID);

        Notification n2 = new Notification();
        n2.setCategory(NotificationCategory.PROMOTIONAL);
        n2.setType(NotificationType.PROMOTION);
        n2.setTitle("Promo");
        n2.setMessage("Hello");
        n2.setStatus(NotificationStatus.SENT);
        n2.setBroadcastId(NOTIFICATION_ID);

        when(notificationRepository.findPublicPromotional(any(Pageable.class)))
                .thenReturn(List.of(n1, n2));

        com.anush.hamrospace.common.pagination.PaginationRequest req = new com.anush.hamrospace.common.pagination.PaginationRequest();
        req.setPageNumber(0);
        req.setPageSize(10);
        var response = service.getPublicNotifications(req);

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).title()).isEqualTo("Promo");
    }

    @Test
    @SuppressWarnings("unchecked")
    void getPublicNotificationsExcludesSingleUserPromotional() {
        User singleRecipient = new User();
        singleRecipient.setId(OTHER_USER_ID);
        when(userRepository.findByIdAndDeletedAtIsNull(OTHER_USER_ID)).thenReturn(Optional.of(singleRecipient));

        User a = new User();
        a.setId(USER_ID);
        User b = new User();
        b.setId(OTHER_USER_ID);
        when(userRepository.findByStatusAndDeletedAtIsNull(UserStatus.ACTIVE)).thenReturn(List.of(a, b));

        service.createPromotional(new PromotionalNotificationRequest(
                "Private promo", "Only for one user", NotificationType.PROMOTION,
                PromotionalNotificationRequest.Audience.SINGLE_USER, OTHER_USER_ID, null));
        service.createPromotional(new PromotionalNotificationRequest(
                "Public promo", "For everyone", NotificationType.PROMOTION,
                PromotionalNotificationRequest.Audience.ALL_USERS, null, null));

        ArgumentCaptor<List<Notification>> saveCaptor = ArgumentCaptor.forClass(List.class);
        verify(notificationRepository, times(2)).saveAll(saveCaptor.capture());
        List<Notification> saved = new java.util.ArrayList<>();
        saveCaptor.getAllValues().forEach(saved::addAll);

        when(notificationRepository.findPublicPromotional(any(Pageable.class))).thenReturn(saved);

        PaginationRequest request = new PaginationRequest();
        request.setPageNumber(0);
        request.setPageSize(10);
        PageResponse<NotificationResponse> response = service.getPublicNotifications(request);

        assertThat(response.getContent()).extracting(NotificationResponse::title)
                .containsExactly("Public promo");
    }

    private static void authenticate(UUID userId) {
        UserPrincipal principal = new UserPrincipal(
                userId, userId + "@example.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    void getAdminBroadcastsIncludesSingleUserPromotional() {
        UserPrincipal admin = new UserPrincipal(
                USER_ID, "admin@example.com", UserRole.ADMIN, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
        try {
            Notification single = new Notification();
            single.setId(NOTIFICATION_ID);
            single.setCategory(NotificationCategory.PROMOTIONAL);
            single.setType(NotificationType.PROMOTION);
            single.setTitle("Private single promo");
            single.setMessage("Only one user");
            single.setStatus(NotificationStatus.SCHEDULED);
            single.setAudience(NotificationAudience.SINGLE_USER);
            single.setBroadcastId(OTHER_USER_ID);

            when(notificationRepository.findAdminBroadcasts(
                    eq(NotificationStatus.SCHEDULED), any(Pageable.class)))
                    .thenReturn(List.of(single));

            PageResponse<com.anush.hamrospace.notification.dto.response.AdminBroadcastResponse> response =
                    service.getAdminBroadcasts(NotificationStatus.SCHEDULED, new PaginationRequest());

            assertThat(response.getContent()).hasSize(1);
            assertThat(response.getContent().get(0).title()).isEqualTo("Private single promo");
        } finally {
            authenticate(USER_ID);
        }
    }
}
