package com.anush.hamrospace.listing.entity;

import com.anush.hamrospace.amenity.entity.Amenity;
import com.anush.hamrospace.common.entity.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "listing_type_amenities", uniqueConstraints = @UniqueConstraint(
        name = "uk_listing_type_amenity",
        columnNames = { "listing_type_id", "amenity_id" }))
public class ListingTypeAmenity extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_type_id", nullable = false)
    private ListingType listingType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "amenity_id", nullable = false)
    private Amenity amenity;

    @Column(name = "display_order", nullable = false)
    private int displayOrder = 0;
}
