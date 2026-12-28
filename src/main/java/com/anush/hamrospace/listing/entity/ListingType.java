package com.anush.hamrospace.listing.entity;

import java.util.LinkedHashSet;
import java.util.Set;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.listing.enums.ListingPurpose;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "listing_types")
public class ListingType extends BaseEntity {

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 255)
    private String icon;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "allowed_purposes", nullable = false, columnDefinition = "jsonb")
    private Set<ListingPurpose> allowedPurposes = new LinkedHashSet<>();

    @Column(name = "is_active", nullable = false)
    private boolean active = true;
}
