package com.anush.hamrospace.listing.entity;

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
@Table(name = "listing_type_specifications", uniqueConstraints = @UniqueConstraint(
        name = "uk_listing_type_specification",
        columnNames = { "listing_type_id", "specification_id" }))
public class ListingTypeSpecification extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_type_id", nullable = false)
    private ListingType listingType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "specification_id", nullable = false)
    private SpecDefinition specification;

    @Column(nullable = false)
    private boolean required = false;

    @Column(nullable = false)
    private boolean highlight = false;

    @Column(name = "display_order", nullable = false)
    private int displayOrder = 0;
}
