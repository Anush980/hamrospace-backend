package com.anush.hamrospace.notification.service.impl;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.security.util.SecurityUtil;
import com.anush.hamrospace.notification.dto.request.PromotionalNotificationRequest;
import com.anush.hamrospace.notification.dto.response.AdminBroadcastResponse;
import com.anush.hamrospace.notification.dto.response.NotificationResponse;
import com.anush.hamrospace.notification.dto.response.UnreadCountResponse;
import com.anush.hamrospace.notification.entity.Notification;
import com.anush.hamrospace.notification.enums.NotificationAudience;
import com.anush.hamrospace.notification.enums.NotificationCategory;
import com.anush.hamrospace.notification.enums.NotificationRecurrence;
import com.anush.hamrospace.notification.enums.NotificationStatus;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.notification.push.PushMessage;
import com.anush.hamrospace.notification.push.PushNotificationSender;
import com.anush.hamrospace.notification.repository.DeviceTokenRepository;
import com.anush.hamrospace.notification.repository.NotificationRepository;
import com.anush.hamrospace.notification.service.NotificationService;
import com.anush.hamrospace.user.entity.User;
import com.anush.hamrospace.user.enums.UserStatus;
import com.anush.hamrospace.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class NotificationServiceImpl implements NotificationService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int DISPATCH_BATCH_SIZE = 200;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final DeviceTokenRepository deviceTokenRepository;
    private final PushNotificationSender pushNotificationSender;

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getMyNotifications(NotificationCategory category,
            PaginationRequest paginationRequest) {
        UUID userId = SecurityUtil.getCurrentUserId();
        Page<Notification> page = notificationRepository.findInbox(userId, category, pageable(paginationRequest));
        return PageResponse.from(page, this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount() {
        UUID userId = SecurityUtil.getCurrentUserId();
        return new UnreadCountResponse(notificationRepository.countUnread(userId));
    }

    @Override
    public void markAsRead(UUID notificationId) {
        UUID userId = SecurityUtil.getCurrentUserId();
        Notification notification = notificationRepository
                .findByIdAndRecipientIdAndDeletedAtIsNull(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));

        if (notification.getStatus() != NotificationStatus.SENT) {
            throw new ResourceNotFoundException("Notification not found");
        }

        if (!notification.isRead()) {
            notification.setRead(true);
            notification.setReadAt(Instant.now());
            notificationRepository.save(notification);
        }
    }

    @Override
    public void markAllAsRead() {
        UUID userId = SecurityUtil.getCurrentUserId();
        notificationRepository.markAllRead(userId, Instant.now());
    }

    @Override
    public void notifyUser(UUID recipientId, NotificationType type, String title, String message,
            String referenceType, UUID referenceId) {
        User recipient = userRepository.findByIdAndDeletedAtIsNull(recipientId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Notification notification = new Notification();
        notification.setRecipient(recipient);
        notification.setCategory(NotificationCategory.IMPORTANT);
        notification.setType(type);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setReferenceType(referenceType);
        notification.setReferenceId(referenceId);
        notification.setStatus(NotificationStatus.SENT);
        notification.setSentAt(Instant.now());
        notificationRepository.save(notification);

        sendPushToUsers(List.of(recipientId), notification);
    }

    @Override
    public int createPromotional(PromotionalNotificationRequest request) {
        validatePromotionalRequest(request);

        List<User> recipients = resolveRecipients(request);
        if (recipients.isEmpty()) {
            throw new BadRequestException("No recipients found for this notification");
        }

        NotificationRecurrence recurrence = request.recurrence() != null
                ? request.recurrence()
                : NotificationRecurrence.NONE;
        Instant now = Instant.now();
        boolean schedule = request.scheduledAt() != null && request.scheduledAt().isAfter(now);
        Instant scheduledAt = schedule ? request.scheduledAt() : now;
        NotificationStatus status = schedule ? NotificationStatus.SCHEDULED : NotificationStatus.SENT;
        Instant sentAt = schedule ? null : now;
        UUID broadcastId = UUID.randomUUID();

        NotificationAudience audience = request.audience() == PromotionalNotificationRequest.Audience.SINGLE_USER
                ? NotificationAudience.SINGLE_USER
                : NotificationAudience.ALL_USERS;
        List<Notification> notifications = buildBroadcastBatch(
                recipients,
                request.type(),
                request.title().trim(),
                request.message().trim(),
                audience,
                scheduledAt,
                sentAt,
                status,
                schedule ? recurrence : NotificationRecurrence.NONE,
                broadcastId);

        notificationRepository.saveAll(notifications);

        if (!schedule) {
            List<UUID> recipientIds = recipients.stream().map(User::getId).toList();
            sendPushToUsers(recipientIds, notifications.get(0));
            if (request.audience() == PromotionalNotificationRequest.Audience.ALL_USERS) {
                sendPushToAnonymousDevices(notifications.get(0));
            }
            if (recurrence != NotificationRecurrence.NONE) {
                Instant nextAt = nextOccurrence(now, recurrence);
                List<Notification> nextBatch = buildBroadcastBatch(
                        recipients,
                        request.type(),
                        request.title().trim(),
                        request.message().trim(),
                        audience,
                        nextAt,
                        null,
                        NotificationStatus.SCHEDULED,
                        recurrence,
                        UUID.randomUUID());
                notificationRepository.saveAll(nextBatch);
            }
        }

        return notifications.size();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> getPublicNotifications(PaginationRequest paginationRequest) {
        int page = paginationRequest == null || paginationRequest.getPageNumber() == null || paginationRequest.getPageNumber() < 0
                ? 0 : paginationRequest.getPageNumber();
        int size = paginationRequest == null || paginationRequest.getPageSize() == null || paginationRequest.getPageSize() < 1
                ? 10 : Math.min(paginationRequest.getPageSize(), MAX_PAGE_SIZE);

        // Fetch extra rows to account for per-user fan-out duplicates, then dedupe.
        int fetchSize = Math.min(Math.max((page + 1) * size * 10, 50), 500);
        List<Notification> rows = notificationRepository.findPublicPromotional(PageRequest.of(0, fetchSize));
        java.util.LinkedHashMap<String, Notification> deduped = new java.util.LinkedHashMap<>();
        for (Notification n : rows) {
            if (n.getAudience() == NotificationAudience.SINGLE_USER) {
                continue;
            }
            String key = n.getBroadcastId() != null
                    ? "b:" + n.getBroadcastId()
                    : "f:" + n.getType() + "|" + n.getTitle() + "|" + n.getMessage() + "|" + n.getSentAt();
            deduped.putIfAbsent(key, n);
        }
        List<NotificationResponse> all = deduped.values().stream().map(this::toResponse).toList();
        int from = Math.min(page * size, all.size());
        int to = Math.min(from + size, all.size());
        List<NotificationResponse> items = all.subList(from, to);
        int totalPages = (int) Math.ceil((double) all.size() / (double) size);
        return PageResponse.<NotificationResponse>builder()
                .content(items)
                .page(page)
                .size(size)
                .totalElements(all.size())
                .totalPages(totalPages)
                .hasNext(page + 1 < totalPages)
                .hasPrevious(page > 0)
                .build();
    }

    @Override
    public int dispatchDueNotifications() {
        Instant now = Instant.now();
        List<Notification> due = notificationRepository.findDueScheduled(now,
                PageRequest.of(0, DISPATCH_BATCH_SIZE));
        if (due.isEmpty()) {
            return 0;
        }

        for (Notification notification : due) {
            notification.setStatus(NotificationStatus.SENT);
            notification.setSentAt(now);
        }
        notificationRepository.saveAll(due);

        // Push after status is persisted so a push failure doesn't leave rows SCHEDULED forever.
        for (Notification notification : due) {
            UUID recipientId = notification.getRecipient() != null ? notification.getRecipient().getId() : null;
            if (recipientId != null) {
                sendPushToUsers(List.of(recipientId), notification);
            }
        }

        // Promotional broadcasts should also reach anonymous/guest devices.
        java.util.Set<UUID> pushedBroadcasts = new java.util.HashSet<>();
        for (Notification notification : due) {
            if (notification.getCategory() == NotificationCategory.PROMOTIONAL
                    && notification.getBroadcastId() != null
                    && pushedBroadcasts.add(notification.getBroadcastId())) {
                sendPushToAnonymousDevices(notification);
            }
        }

        scheduleNextRecurringBatches(due);

        return due.size();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AdminBroadcastResponse> getAdminBroadcasts(
            NotificationStatus status,
            PaginationRequest paginationRequest) {
        int page = paginationRequest == null || paginationRequest.getPageNumber() == null
                || paginationRequest.getPageNumber() < 0 ? 0 : paginationRequest.getPageNumber();
        int size = paginationRequest == null || paginationRequest.getPageSize() == null
                || paginationRequest.getPageSize() < 1 ? 20 : Math.min(paginationRequest.getPageSize(), MAX_PAGE_SIZE);

        int fetchSize = Math.min(Math.max((page + 1) * size * 15, 100), 1000);
        List<Notification> rows = notificationRepository.findAdminBroadcasts(status, PageRequest.of(0, fetchSize));

        // Admins must see every broadcast they created, including SINGLE_USER promos.
        // Only the public feed filters SINGLE_USER audiences out.
        java.util.LinkedHashMap<String, List<Notification>> grouped = new java.util.LinkedHashMap<>();
        for (Notification n : rows) {
            String key = n.getBroadcastId() != null
                    ? n.getBroadcastId().toString()
                    : n.getId().toString();
            grouped.computeIfAbsent(key, ignored -> new java.util.ArrayList<>()).add(n);
        }

        List<AdminBroadcastResponse> all = grouped.values().stream().map(group -> {
            Notification head = group.get(0);
            NotificationRecurrence rec = head.getRecurrence() != null
                    ? head.getRecurrence()
                    : NotificationRecurrence.NONE;
            return new AdminBroadcastResponse(
                    head.getBroadcastId() != null ? head.getBroadcastId() : head.getId(),
                    head.getType(),
                    head.getTitle(),
                    head.getMessage(),
                    head.getStatus(),
                    rec,
                    group.size(),
                    head.getScheduledAt(),
                    head.getSentAt(),
                    head.getCreatedAt());
        }).toList();

        int from = Math.min(page * size, all.size());
        int to = Math.min(from + size, all.size());
        List<AdminBroadcastResponse> items = all.subList(from, to);
        int totalPages = (int) Math.ceil((double) all.size() / (double) size);
        return PageResponse.<AdminBroadcastResponse>builder()
                .content(items)
                .page(page)
                .size(size)
                .totalElements(all.size())
                .totalPages(totalPages)
                .hasNext(page + 1 < totalPages)
                .hasPrevious(page > 0)
                .build();
    }

    @Override
    public void stopBroadcast(UUID broadcastId) {
        if (!notificationRepository.existsByBroadcastIdAndDeletedAtIsNull(broadcastId)) {
            throw new ResourceNotFoundException("Broadcast not found");
        }
        notificationRepository.cancelScheduledByBroadcastId(broadcastId);
        notificationRepository.stopRecurrenceByBroadcastId(broadcastId);
    }

    private void scheduleNextRecurringBatches(List<Notification> due) {
        java.util.LinkedHashMap<UUID, List<Notification>> recurringGroups = new java.util.LinkedHashMap<>();
        for (Notification n : due) {
            if (n.getCategory() == NotificationCategory.PROMOTIONAL
                    && n.getBroadcastId() != null
                    && n.getRecurrence() != null
                    && n.getRecurrence() != NotificationRecurrence.NONE) {
                recurringGroups.computeIfAbsent(n.getBroadcastId(), ignored -> new java.util.ArrayList<>()).add(n);
            }
        }
        for (List<Notification> group : recurringGroups.values()) {
            Notification head = group.get(0);
            Instant base = head.getScheduledAt() != null ? head.getScheduledAt() : Instant.now();
            Instant nextAt = nextOccurrence(base, head.getRecurrence());
            UUID nextBroadcastId = UUID.randomUUID();
            List<User> recipients = group.stream()
                    .map(Notification::getRecipient)
                    .filter(java.util.Objects::nonNull)
                    .toList();
            if (recipients.isEmpty()) {
                continue;
            }
            List<Notification> nextBatch = buildBroadcastBatch(
                    recipients,
                    head.getType(),
                    head.getTitle(),
                    head.getMessage(),
                    head.getAudience() != null ? head.getAudience() : NotificationAudience.ALL_USERS,
                    nextAt,
                    null,
                    NotificationStatus.SCHEDULED,
                    head.getRecurrence(),
                    nextBroadcastId);
            notificationRepository.saveAll(nextBatch);
        }
    }

    private List<Notification> buildBroadcastBatch(
            List<User> recipients,
            NotificationType type,
            String title,
            String message,
            NotificationAudience audience,
            Instant scheduledAt,
            Instant sentAt,
            NotificationStatus status,
            NotificationRecurrence recurrence,
            UUID broadcastId) {
        return recipients.stream().map(recipient -> {
            Notification notification = new Notification();
            notification.setRecipient(recipient);
            notification.setCategory(NotificationCategory.PROMOTIONAL);
            notification.setAudience(audience);
            notification.setType(type);
            notification.setTitle(title);
            notification.setMessage(message);
            notification.setScheduledAt(scheduledAt);
            notification.setStatus(status);
            notification.setSentAt(sentAt);
            notification.setBroadcastId(broadcastId);
            notification.setRecurrence(recurrence);
            return notification;
        }).toList();
    }

    private Instant nextOccurrence(Instant from, NotificationRecurrence recurrence) {
        return switch (recurrence) {
            case DAILY -> from.plus(1, java.time.temporal.ChronoUnit.DAYS);
            case WEEKLY -> from.plus(7, java.time.temporal.ChronoUnit.DAYS);
            case NONE -> from;
        };
    }

    private void sendPushToUsers(List<UUID> recipientIds, Notification notification) {
        if (!pushNotificationSender.isEnabled() || recipientIds == null || recipientIds.isEmpty()) {
            return;
        }
        try {
            List<String> tokens = deviceTokenRepository
                    .findByUserIdInAndActiveTrueAndDeletedAtIsNull(recipientIds)
                    .stream()
                    .map(t -> t.getToken())
                    .filter(t -> t != null && !t.isBlank())
                    .distinct()
                    .toList();
            sendPushTokens(tokens, notification);
        } catch (Exception e) {
            // Push delivery must never break inbox notification creation.
            log.warn("Push delivery failed for notification {}: {}", notification.getId(), e.getMessage());
        }
    }

    private void sendPushToAnonymousDevices(Notification notification) {
        if (!pushNotificationSender.isEnabled()) {
            return;
        }
        try {
            List<String> tokens = deviceTokenRepository
                    .findByUserIsNullAndActiveTrueAndDeletedAtIsNull()
                    .stream()
                    .map(t -> t.getToken())
                    .filter(t -> t != null && !t.isBlank())
                    .distinct()
                    .toList();
            sendPushTokens(tokens, notification);
        } catch (Exception e) {
            log.warn("Anonymous push delivery failed for notification {}: {}", notification.getId(), e.getMessage());
        }
    }

    private void sendPushTokens(List<String> tokens, Notification notification) {
        if (tokens == null || tokens.isEmpty()) {
            return;
        }
        PushMessage message = new PushMessage(
                notification.getTitle(),
                notification.getMessage(),
                Map.of(
                        "notificationId", String.valueOf(notification.getId()),
                        "type", notification.getType().name(),
                        "category", notification.getCategory().name(),
                        "referenceType", notification.getReferenceType() == null ? "" : notification.getReferenceType(),
                        "referenceId", notification.getReferenceId() == null ? "" : String.valueOf(notification.getReferenceId())));
        pushNotificationSender.sendToTokens(tokens, message);
    }

    private void validatePromotionalRequest(PromotionalNotificationRequest request) {
        if (request.type() != NotificationType.PROMOTION && request.type() != NotificationType.ANNOUNCEMENT) {
            throw new BadRequestException("Promotional notifications must use PROMOTION or ANNOUNCEMENT type");
        }

        if (request.audience() == PromotionalNotificationRequest.Audience.SINGLE_USER) {
            if (request.recipientId() == null) {
                throw new BadRequestException("recipientId is required for SINGLE_USER audience");
            }
        } else if (request.recipientId() != null) {
            throw new BadRequestException("recipientId must be empty for ALL_USERS audience");
        }
    }

    private List<User> resolveRecipients(PromotionalNotificationRequest request) {
        if (request.audience() == PromotionalNotificationRequest.Audience.SINGLE_USER) {
            User user = userRepository.findByIdAndDeletedAtIsNull(request.recipientId())
                    .orElseThrow(() -> new ResourceNotFoundException("Recipient user not found"));
            return List.of(user);
        }

        return userRepository.findByStatusAndDeletedAtIsNull(UserStatus.ACTIVE);
    }

    private Pageable pageable(PaginationRequest request) {
        int page = request == null || request.getPageNumber() == null || request.getPageNumber() < 0
                ? 0
                : request.getPageNumber();
        int size = request == null || request.getPageSize() == null || request.getPageSize() < 1
                ? 10
                : Math.min(request.getPageSize(), MAX_PAGE_SIZE);
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    private NotificationResponse toResponse(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getCategory(),
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getReferenceType(),
                notification.getReferenceId(),
                notification.isRead(),
                notification.getReadAt(),
                notification.getScheduledAt(),
                notification.getSentAt(),
                notification.getStatus(),
                notification.getCreatedAt());
    }
}
