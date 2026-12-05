package com.anush.hamrospace.bookmark.entity;

import com.anush.hamrospace.common.entity.BaseEntity;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.user.entity.User;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;

/**
 * A listing saved by a user. The row is soft-deleted when the user removes the
 * bookmark and restored if they save the same listing again.
 */
@Entity
@Table(name = "bookmarks", uniqueConstraints = @UniqueConstraint(
        name = "uk_bookmark_user_listing", columnNames = { "user_id", "listing_id" }))
@Getter
@Setter
public class Bookmark extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "listing_id", nullable = false)
    private Listing listing;
}
