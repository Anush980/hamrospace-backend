package com.anush.hamrospace.notification.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.notification.entity.Notification;
import com.anush.hamrospace.notification.enums.NotificationCategory;
import com.anush.hamrospace.notification.enums.NotificationStatus;

public interface NotificationRepository extends AbstractRepository<Notification> {

    @Query("""
            select n from Notification n
            where n.recipient.id = :recipientId
              and n.deletedAt is null
              and n.status = com.anush.hamrospace.notification.enums.NotificationStatus.SENT
              and (:category is null or n.category = :category)
            order by n.createdAt desc
            """)
    Page<Notification> findInbox(@Param("recipientId") UUID recipientId,
            @Param("category") NotificationCategory category,
            Pageable pageable);

    @Query("""
            select count(n) from Notification n
            where n.recipient.id = :recipientId
              and n.deletedAt is null
              and n.status = com.anush.hamrospace.notification.enums.NotificationStatus.SENT
              and n.read = false
            """)
    long countUnread(@Param("recipientId") UUID recipientId);

    Optional<Notification> findByIdAndRecipientIdAndDeletedAtIsNull(UUID id, UUID recipientId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
               set n.read = true, n.readAt = :readAt
             where n.recipient.id = :recipientId
               and n.deletedAt is null
               and n.status = com.anush.hamrospace.notification.enums.NotificationStatus.SENT
               and n.read = false
            """)
    int markAllRead(@Param("recipientId") UUID recipientId, @Param("readAt") Instant readAt);

    @Query("""
            select n from Notification n
            where n.deletedAt is null
              and n.status = com.anush.hamrospace.notification.enums.NotificationStatus.SCHEDULED
              and n.scheduledAt <= :now
            order by n.scheduledAt asc
            """)
    List<Notification> findDueScheduled(@Param("now") Instant now, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
               set n.status = com.anush.hamrospace.notification.enums.NotificationStatus.SENT,
                   n.sentAt = :now
             where n.deletedAt is null
               and n.status = com.anush.hamrospace.notification.enums.NotificationStatus.SCHEDULED
               and n.scheduledAt <= :now
            """)
    int dispatchDue(@Param("now") Instant now);

    @Query("""
            select n from Notification n
            where n.deletedAt is null
              and n.status = com.anush.hamrospace.notification.enums.NotificationStatus.SENT
              and n.category = com.anush.hamrospace.notification.enums.NotificationCategory.PROMOTIONAL
              and (n.audience is null
                   or n.audience <> com.anush.hamrospace.notification.enums.NotificationAudience.SINGLE_USER)
            order by n.sentAt desc, n.createdAt desc
            """)
    List<Notification> findPublicPromotional(Pageable pageable);

    @Query("""
            select n from Notification n
            where n.deletedAt is null
              and n.category = com.anush.hamrospace.notification.enums.NotificationCategory.PROMOTIONAL
              and (:status is null or n.status = :status)
            order by n.createdAt desc
            """)
    List<Notification> findAdminBroadcasts(@Param("status") NotificationStatus status, Pageable pageable);

    boolean existsByBroadcastIdAndDeletedAtIsNull(UUID broadcastId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
               set n.status = com.anush.hamrospace.notification.enums.NotificationStatus.CANCELLED,
                   n.recurrence = com.anush.hamrospace.notification.enums.NotificationRecurrence.NONE
             where n.broadcastId = :broadcastId
               and n.deletedAt is null
               and n.status = com.anush.hamrospace.notification.enums.NotificationStatus.SCHEDULED
            """)
    int cancelScheduledByBroadcastId(@Param("broadcastId") UUID broadcastId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Notification n
               set n.recurrence = com.anush.hamrospace.notification.enums.NotificationRecurrence.NONE
             where n.broadcastId = :broadcastId
               and n.deletedAt is null
            """)
    int stopRecurrenceByBroadcastId(@Param("broadcastId") UUID broadcastId);
}
