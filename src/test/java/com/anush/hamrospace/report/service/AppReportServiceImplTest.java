package com.anush.hamrospace.report.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.enums.ListingReportStatus;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.service.NotificationService;
import com.anush.hamrospace.report.dto.request.AppReportCreateRequest;
import com.anush.hamrospace.report.entity.AppReport;
import com.anush.hamrospace.report.enums.AppReportTopic;
import com.anush.hamrospace.report.repository.AppReportRepository;
import com.anush.hamrospace.report.service.impl.AppReportServiceImpl;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class AppReportServiceImplTest {

    private static final UUID REPORTER_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();

    @Mock
    private AppReportRepository reportRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;

    private AppReportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AppReportServiceImpl(reportRepository, userRepository, notificationService);
        ReflectionTestUtils.setField(service, "reportAlertThreshold", 20);
        UserPrincipal principal = new UserPrincipal(
                REPORTER_ID, "reporter@test.com", UserRole.USER, UserStatus.ACTIVE);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void submitReportSavesAndNotifiesAdminsAtThreshold() {
        User reporter = new User();
        reporter.setId(REPORTER_ID);
        reporter.setEmail("reporter@test.com");
        User admin = new User();
        admin.setId(ADMIN_ID);

        when(userRepository.findByIdAndDeletedAtIsNull(REPORTER_ID)).thenReturn(Optional.of(reporter));
        when(reportRepository.save(any(AppReport.class))).thenAnswer(inv -> {
            AppReport r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });
        when(reportRepository.countByTopicAndDeletedAtIsNull(AppReportTopic.MAP_OR_LOCATION_ISSUE))
                .thenReturn(20L);
        when(userRepository.findByRoleAndStatusAndDeletedAtIsNull(UserRole.ADMIN, UserStatus.ACTIVE))
                .thenReturn(List.of(admin));

        var resp = service.submitReport(new AppReportCreateRequest(
                AppReportTopic.MAP_OR_LOCATION_ISSUE, "Map pins slow", "ANDROID", "1.0.0"));

        assertThat(resp.topic()).isEqualTo(AppReportTopic.MAP_OR_LOCATION_ISSUE);
        assertThat(resp.status()).isEqualTo(ListingReportStatus.OPEN);
        verify(notificationService).notifyUser(
                eq(ADMIN_ID),
                eq(NotificationType.ANNOUNCEMENT),
                eq("App issue alert: MAP_OR_LOCATION_ISSUE"),
                any(),
                eq("APP_REPORT"),
                eq(null));
    }

    @Test
    void submitReportRequiresMessageForOtherTopic() {
        assertThatThrownBy(() -> service.submitReport(new AppReportCreateRequest(
                AppReportTopic.OTHER, "  ", "ANDROID", null)))
                .isInstanceOf(BadRequestException.class);
    }
}
