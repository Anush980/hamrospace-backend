package com.anush.hamrospace.listing.service.impl;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.pagination.PaginationUtil;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.listing.dto.request.ListingReportCreateRequest;
import com.anush.hamrospace.listing.dto.request.ListingReportStatusRequest;
import com.anush.hamrospace.listing.dto.response.ListingReportResponse;
import com.anush.hamrospace.listing.dto.response.ReportedListingSummaryResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.entity.ListingReport;
import com.anush.hamrospace.listing.enums.ListingReportReason;
import com.anush.hamrospace.listing.enums.ListingReportStatus;
import com.anush.hamrospace.listing.enums.ListingStatus;
import com.anush.hamrospace.listing.repository.ListingReportRepository;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.service.ListingReportService;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.service.NotificationService;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserRole;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class ListingReportServiceImpl implements ListingReportService {

    private final ListingReportRepository reportRepository;
    private final ListingRepository listingRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Value("${app.listing.report-alert-threshold:20}")
    private int reportAlertThreshold;

    @Override
    public ListingReportResponse reportListing(UUID listingId, ListingReportCreateRequest request) {
        UUID reporterId = SecurityUtil.getCurrentUserId();
        Listing listing = listingRepository.findByIdAndDeletedAtIsNull(listingId)
                .orElseThrow(() -> new ResourceNotFoundException("Listing not found"));

        if (listing.getHost() != null && reporterId.equals(listing.getHost().getId())) {
            throw new BadRequestException("You cannot report your own listing");
        }

        if (reportRepository.existsByListingIdAndReporterIdAndDeletedAtIsNull(listingId, reporterId)) {
            throw new ConflictException("You have already reported this listing");
        }

        String message = request.message() == null ? null : request.message().trim();
        if (request.reason() == ListingReportReason.OTHER && (message == null || message.isEmpty())) {
            throw new BadRequestException("Please describe the issue when selecting Other");
        }

        User reporter = userRepository.findByIdAndDeletedAtIsNull(reporterId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ListingReport report = new ListingReport();
        report.setListing(listing);
        report.setReporter(reporter);
        report.setReason(request.reason());
        report.setMessage(message);
        report.setStatus(ListingReportStatus.OPEN);

        ListingReport saved = reportRepository.save(report);

        long totalReports = reportRepository.countByListingIdAndDeletedAtIsNull(listingId);
        if (reportAlertThreshold > 0 && totalReports >= reportAlertThreshold
                && totalReports % reportAlertThreshold == 0) {
            notifyAdminsOfHighReportCount(listing, totalReports);
        }

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ReportedListingSummaryResponse> getReportedListingSummaries(PaginationRequest paginationRequest) {
        Pageable base = PaginationUtil.of(paginationRequest);
        Pageable pageable = PageRequest.of(base.getPageNumber(), base.getPageSize());
        Page<Object[]> page = reportRepository.findReportedListingSummaries(pageable);
        Page<ReportedListingSummaryResponse> mapped = page.map(row -> new ReportedListingSummaryResponse(
                (UUID) row[0],
                (String) row[1],
                (String) row[2],
                (ListingStatus) row[3],
                Boolean.TRUE.equals(row[4]),
                Boolean.TRUE.equals(row[5]),
                null,
                ((Number) row[6]).longValue(),
                row[7] == null ? 0L : ((Number) row[7]).longValue(),
                (Instant) row[8]));
        return PageResponse.from(mapped);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ListingReportResponse> getReports(
            UUID listingId,
            ListingReportStatus status,
            ListingReportReason reason,
            PaginationRequest paginationRequest) {
        Pageable pageable = PaginationUtil.of(paginationRequest);
        Page<ListingReport> page = reportRepository.findReports(listingId, status, reason, pageable);
        return PageResponse.from(page.map(this::toResponse));
    }

    @Override
    public ListingReportResponse updateReportStatus(UUID reportId, ListingReportStatusRequest request) {
        ListingReport report = reportRepository.findById(reportId)
                .filter(r -> r.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("Listing report not found"));
        report.setStatus(request.status());
        return toResponse(reportRepository.save(report));
    }

    private void notifyAdminsOfHighReportCount(Listing listing, long totalReports) {
        try {
            List<User> admins = userRepository.findByRoleAndStatusAndDeletedAtIsNull(
                    UserRole.ADMIN, UserStatus.ACTIVE);
            String title = "Listing reached " + totalReports + " reports";
            String msg = "\"" + listing.getTitle() + "\" has received " + totalReports
                    + " reports. Please review it in the Admin Panel.";
            for (User admin : admins) {
                notificationService.notifyUser(
                        admin.getId(),
                        NotificationType.ANNOUNCEMENT,
                        title,
                        msg,
                        "LISTING",
                        listing.getId());
            }
        } catch (Exception ex) {
            log.warn("Failed to notify admins for listing {} reports: {}", listing.getId(), ex.getMessage());
        }
    }

    private ListingReportResponse toResponse(ListingReport r) {
        Listing l = r.getListing();
        User u = r.getReporter();
        String name = u.getProfile() != null ? u.getProfile().getFullName() : null;
        return new ListingReportResponse(
                r.getId(),
                l.getId(),
                l.getTitle(),
                l.getAddress(),
                u.getId(),
                name,
                u.getEmail(),
                r.getReason(),
                r.getMessage(),
                r.getStatus(),
                r.getCreatedAt());
    }
}
