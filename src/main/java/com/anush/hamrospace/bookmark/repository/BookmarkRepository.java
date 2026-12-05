package com.anush.hamrospace.bookmark.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.bookmark.entity.Bookmark;
import com.anush.hamrospace.common.repository.AbstractRepository;

public interface BookmarkRepository extends AbstractRepository<Bookmark> {

    Optional<Bookmark> findByUserIdAndListingId(UUID userId, UUID listingId);

    Optional<Bookmark> findByUserIdAndListingIdAndDeletedAtIsNull(UUID userId, UUID listingId);

    Page<Bookmark> findByUserIdAndDeletedAtIsNull(UUID userId, Pageable pageable);

    @Query("""
            select b.listing.id
            from Bookmark b
            where b.user.id = :userId and b.deletedAt is null
            order by b.updatedAt desc
            """)
    List<UUID> findListingIdsByUserId(@Param("userId") UUID userId);
}
