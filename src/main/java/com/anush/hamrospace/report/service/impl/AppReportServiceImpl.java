package com.anush.hamrospace.report.service.impl;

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
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.listing.dto.request.ListingReportStatusRequest;
import com.anush.hamrospace.listing.enums.ListingReportStatus;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.service.NotificationService;
import com.anush.hamrospace.report.dto.request.AppReportCreateRequest;
import com.anush.hamrospace.report.dto.response.AppReportResponse;
import com.anush.hamrospace.report.dto.response.AppReportTopicSummaryResponse;
import com.anush.hamrospace.report.entity.AppReport;
import com.anush.hamrospace.report.enums.AppReportTopic;
import com.anush.hamrospace.report.repository.AppReportRepository;
import com.anush.hamrospace.report.service.AppReportService;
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
public class AppReportServiceImpl implements AppReportService {

    private final AppReportRepository reportRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Value("${app.listing.report-alert-threshold:20}")
    private int reportAlertThreshold;

    @Override
    public AppReportResponse submitReport(AppReportCreateRequest request) {
        UUID reporterId = SecurityUtil.getCurrentUserId();
        String message = request.message() == null ? null : request.message().trim();
        if (request.topic() == AppReportTopic.OTHER && (message == null || message.isEmpty())) {
            throw new BadRequestException("Please describe the issue when selecting Other");
        }

        User reporter = userRepository.findByIdAndDeletedAtIsNull(reporterId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        AppReport report = new AppReport();
        report.setReporter(reporter);
        report.setTopic(request.topic());
        report.setMessage(message);
        report.setPlatform(request.platform());
        report.setAppVersion(request.appVersion());
        report.setStatus(ListingReportStatus.OPEN);

        AppReport saved = reportRepository.save(report);

        long totalForTopic = reportRepository.countByTopicAndDeletedAtIsNull(request.topic());
        if (reportAlertThreshold > 0 && totalForTopic >= reportAlertThreshold
                && totalForTopic % reportAlertThreshold == 0) {
            notifyAdmins(request.topic(), totalForTopic);
        }

        return toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AppReportTopicSummaryResponse> getTopicSummaries(PaginationRequest paginationRequest) {
        Pageable base = PaginationUtil.of(paginationRequest);
        Pageable pageable = PageRequest.of(base.getPageNumber(), base.getPageSize());
        Page<Object[]> page = reportRepository.findTopicSummaries(pageable);
        Page<AppReportTopicSummaryResponse> mapped = page.map(row -> new AppReportTopicSummaryResponse(
                (AppReportTopic) row[0],
                ((Number) row[1]).longValue(),
                row[2] == null ? 0L : ((Number) row[2]).longValue(),
                (Instant) row[3]));
        return PageResponse.from(mapped);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AppReportResponse> getReports(
            AppReportTopic topic,
            ListingReportStatus status,
            PaginationRequest paginationRequest) {
        Pageable pageable = PaginationUtil.of(paginationRequest);
        return PageResponse.from(reportRepository.findReports(topic, status, pageable).map(this::toResponse));
    }

    @Override
    public AppReportResponse updateStatus(UUID reportId, ListingReportStatusRequest request) {
        AppReport report = reportRepository.findById(reportId)
                .filter(r -> r.getDeletedAt() == null)
                .orElseThrow(() -> new ResourceNotFoundException("App report not found"));
        report.setStatus(request.status());
        return toResponse(reportRepository.save(report));
    }

    private void notifyAdmins(AppReportTopic topic, long total) {
        try {
            List<User> admins = userRepository.findByRoleAndStatusAndDeletedAtIsNull(
                    UserRole.ADMIN, UserStatus.ACTIVE);
            String title = "App issue alert: " + topic.name();
            String msg = "App issue " + topic.name() + " has reached " + total + " reports.";
            for (User admin : admins) {
                notificationService.notifyUser(
                        admin.getId(),
                        NotificationType.ANNOUNCEMENT,
                        title,
                        msg,
                        "APP_REPORT",
                        null);
            }
        } catch (Exception ex) {
            log.warn("Failed to notify admins for app report topic {}: {}", topic, ex.getMessage());
        }
    }

    private AppReportResponse toResponse(AppReport r) {
        User u = r.getReporter();
        String name = u.getProfile() != null ? u.getProfile().getFullName() : null;
        return new AppReportResponse(
                r.getId(),
                u.getId(),
                name,
                u.getEmail(),
                r.getTopic(),
                r.getMessage(),
                r.getPlatform(),
                r.getAppVersion(),
                r.getStatus(),
                r.getCreatedAt());
    }
}
