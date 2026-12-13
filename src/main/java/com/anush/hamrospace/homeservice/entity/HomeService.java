package com.anush.hamrospace.homeservice.entity;

import java.math.BigDecimal;

import org.locationtech.jts.geom.Point;

import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.user.entity.User;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "home_services")
public class HomeService extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private ServiceCategory category;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(name = "photo_url", length = 500)
    private String photoUrl;

    @Column(length = 1000)
    private String description;

    @Column(name = "services_offered", length = 1000)
    private String servicesOffered;

    @Column(name = "service_charge", precision = 10, scale = 2)
    private BigDecimal serviceCharge;

    @Column(name = "phone_number", nullable = false, length = 30)
    private String phoneNumber;

    @Column(name = "whatsapp_number", length = 30)
    private String whatsappNumber;

    @Column(length = 255)
    private String address;

    @Column(length = 100)
    private String city;

    private Double latitude;
    private Double longitude;

    @Column(columnDefinition = "geometry(Point, 4326)")
    private Point location;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 20)
    private HomeServiceStatus approvalStatus = HomeServiceStatus.APPROVED;

    @Column(name = "rejection_reason", length = 1000)
    private String rejectionReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id")
    private User owner;
}
