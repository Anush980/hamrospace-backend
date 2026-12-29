package com.anush.hamrospace.listing.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.listing.entity.ListingImage;

public interface ListingImageRepository extends AbstractRepository<ListingImage> {

    @Query("""
            select i from ListingImage i
            where i.listing.id in :listingIds
              and i.deletedAt is null
            order by i.displayOrder asc
            """)
    List<ListingImage> findForListings(@Param("listingIds") Collection<UUID> listingIds);
}
