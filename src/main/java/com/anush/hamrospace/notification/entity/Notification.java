package com.anush.hamrospace.notification.entity;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.notification.enums.NotificationAudience;
import com.anush.hamrospace.notification.enums.NotificationCategory;
import com.anush.hamrospace.notification.enums.NotificationRecurrence;
import com.anush.hamrospace.notification.enums.NotificationStatus;
import com.anush.hamrospace.notification.enums.NotificationType;
import com.anush.hamrospace.user.entity.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notification_recipient_sent_created", columnList = "recipient_id, status, created_at"),
        @Index(name = "idx_notification_recipient_read", columnList = "recipient_id, is_read"),
        @Index(name = "idx_notification_status_scheduled", columnList = "status, scheduled_at")
})
@Getter
@Setter
public class Notification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recipient_id", nullable = false)
    private User recipient;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationCategory category;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private NotificationAudience audience;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private NotificationType type;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 1000)
    private String message;

    @Column(name = "reference_type", length = 50)
    private String referenceType;

    @Column(name = "reference_id")
    private UUID referenceId;

    @Column(name = "broadcast_id")
    private UUID broadcastId;

    @Column(name = "is_read", nullable = false)
    private boolean read;

    @Column(name = "read_at")
    private Instant readAt;

    @Column(name = "scheduled_at")
    private Instant scheduledAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private NotificationStatus status = NotificationStatus.SENT;

    @Enumerated(EnumType.STRING)
    @Column(name = "recurrence", length = 20)
    private NotificationRecurrence recurrence = NotificationRecurrence.NONE;
}
