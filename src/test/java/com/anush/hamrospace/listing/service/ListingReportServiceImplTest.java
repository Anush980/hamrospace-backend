package com.anush.hamrospace.listing.service;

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
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.security.user.UserPrincipal;
import com.anush.hamrospace.listing.dto.request.ListingReportCreateRequest;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingReport;
import com.anush.hamrospace.listing.enums.ListingReportReason;
import com.anush.hamrospace.listing.enums.ListingReportStatus;
import com.anush.hamrospace.listing.repository.ListingReportRepository;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.service.impl.ListingReportServiceImpl;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.service.NotificationService;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class ListingReportServiceImplTest {

    private static final UUID LISTING_ID = UUID.randomUUID();
    private static final UUID HOST_ID = UUID.randomUUID();
    private static final UUID REPORTER_ID = UUID.randomUUID();
    private static final UUID ADMIN_ID = UUID.randomUUID();

    @Mock
    private ListingReportRepository reportRepository;
    @Mock
    private ListingRepository listingRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationService notificationService;

    private ListingReportServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ListingReportServiceImpl(
                reportRepository, listingRepository, userRepository, notificationService);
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

    private Listing listing() {
        User host = new User();
        host.setId(HOST_ID);
        Listing l = new Listing();
        l.setId(LISTING_ID);
        l.setTitle("1BHK Flat");
        l.setAddress("Kathmandu");
        l.setHost(host);
        return l;
    }

    private User user(UUID id, UserRole role) {
        User u = new User();
        u.setId(id);
        u.setEmail(id + "@test.com");
        u.setRole(role);
        u.setStatus(UserStatus.ACTIVE);
        return u;
    }

    @Test
    void reportListingSavesReportAndNotifiesAdminsAtThreshold() {
        Listing l = listing();
        User reporter = user(REPORTER_ID, UserRole.USER);
        User admin = user(ADMIN_ID, UserRole.ADMIN);

        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(l));
        when(reportRepository.existsByListingIdAndReporterIdAndDeletedAtIsNull(LISTING_ID, REPORTER_ID))
                .thenReturn(false);
        when(userRepository.findByIdAndDeletedAtIsNull(REPORTER_ID)).thenReturn(Optional.of(reporter));
        when(reportRepository.save(any(ListingReport.class))).thenAnswer(inv -> {
            ListingReport r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });
        when(reportRepository.countByListingIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(20L);
        when(userRepository.findByRoleAndStatusAndDeletedAtIsNull(UserRole.ADMIN, UserStatus.ACTIVE))
                .thenReturn(List.of(admin));

        var resp = service.reportListing(
                LISTING_ID,
                new ListingReportCreateRequest(ListingReportReason.LISTING_MISMATCH, "Photos are old"));

        assertThat(resp.reason()).isEqualTo(ListingReportReason.LISTING_MISMATCH);
        assertThat(resp.status()).isEqualTo(ListingReportStatus.OPEN);
        verify(notificationService).notifyUser(
                eq(ADMIN_ID),
                eq(NotificationType.ANNOUNCEMENT),
                eq("Listing reached 20 reports"),
                any(),
                eq("LISTING"),
                eq(LISTING_ID));
    }

    @Test
    void reportListingRejectsDuplicateReport() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing()));
        when(reportRepository.existsByListingIdAndReporterIdAndDeletedAtIsNull(LISTING_ID, REPORTER_ID))
                .thenReturn(true);

        assertThatThrownBy(() -> service.reportListing(
                LISTING_ID,
                new ListingReportCreateRequest(ListingReportReason.UNFRIENDLY_BEHAVIOUR, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void reportListingRequiresMessageForOtherReason() {
        when(listingRepository.findByIdAndDeletedAtIsNull(LISTING_ID)).thenReturn(Optional.of(listing()));
        when(reportRepository.existsByListingIdAndReporterIdAndDeletedAtIsNull(LISTING_ID, REPORTER_ID))
                .thenReturn(false);

        assertThatThrownBy(() -> service.reportListing(
                LISTING_ID,
                new ListingReportCreateRequest(ListingReportReason.OTHER, "   ")))
                .isInstanceOf(BadRequestException.class);
    }
}
