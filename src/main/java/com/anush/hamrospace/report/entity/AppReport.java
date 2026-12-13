package com.anush.hamrospace.report.entity;

import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.listing.enums.ListingReportStatus;
import com.anush.hamrospace.report.enums.AppReportTopic;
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
@Table(name = "app_reports", indexes = {
        @Index(name = "idx_app_report_topic_status", columnList = "topic, status"),
        @Index(name = "idx_app_report_created", columnList = "created_at")
})
@Getter
@Setter
public class AppReport extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reporter_id", nullable = false)
    private User reporter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AppReportTopic topic;

    @Column(length = 1000)
    private String message;

    @Column(length = 60)
    private String platform;

    @Column(name = "app_version", length = 40)
    private String appVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ListingReportStatus status = ListingReportStatus.OPEN;
}
