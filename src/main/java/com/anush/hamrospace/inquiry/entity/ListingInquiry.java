package com.anush.hamrospace.inquiry.entity;

import java.time.Instant;

import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.inquiry.enums.InquiryStatus;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.user.entity.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "listing_inquiries")
public class ListingInquiry extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false)
    private Listing listing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inquirer_id", nullable = false)
    private User inquirer;

    @Column(columnDefinition = "TEXT")
    private String message;

    @Column(name = "visit_requested_at")
    private Instant visitRequestedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InquiryStatus status = InquiryStatus.PENDING;

    @Column(name = "host_note", length = 1000)
    private String hostNote;
}
