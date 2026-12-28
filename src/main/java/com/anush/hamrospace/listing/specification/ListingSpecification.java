package com.anush.hamrospace.listing.specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.locationtech.jts.geom.Point;
import org.springframework.data.jpa.domain.Specification;

import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.enums.ListingStatus;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;


public class ListingSpecification {

    public static Specification<Listing> buildSpecification(UUID hostId, ListingFilterRequest filter) {
        return buildSpecification(hostId, filter, null);
    }

    public static Specification<Listing> buildSpecification(UUID hostId, ListingFilterRequest filter,
            Point centerPoint) {
        return (root, query, cb) -> {
            if (query != null && Long.class != query.getResultType()) {
                query.distinct(true);
            }

            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));

            if (hostId != null) {
                predicates.add(cb.equal(root.get("host").get("id"), hostId));
            } else {
                // Public search must only expose listings that are switched on and bookable.
                // Newly created listings may be PENDING by design, but RENTED listings must be hidden.
                predicates.add(cb.isTrue(root.get("active")));
                predicates.add(cb.isTrue(root.get("available")));
                predicates.add(cb.notEqual(root.get("status"), ListingStatus.RENTED));
            }

            if (filter != null) {
                if (filter.keyword() != null && !filter.keyword().isBlank()) {
                    String pattern = "%" + filter.keyword().trim().toLowerCase(Locale.ROOT) + "%";
                    predicates.add(cb.or(
                            cb.like(cb.lower(root.get("title")), pattern),
                            cb.like(cb.lower(root.get("tagline")), pattern),
                            cb.like(cb.lower(root.get("address")), pattern),
                            cb.like(cb.lower(root.get("description")), pattern)));
                }
                if (filter.area() != null && !filter.area().isBlank()) {
                    String areaPattern = "%" + filter.area().trim().toLowerCase(Locale.ROOT) + "%";
                    predicates.add(cb.like(cb.lower(root.get("area")), areaPattern));
                }
                if (Boolean.TRUE.equals(filter.verifiedOnly())) {
                    predicates.add(cb.isTrue(root.get("verified")));
                }
                if (filter.minPrice() != null) {
                    predicates.add(cb.greaterThanOrEqualTo(root.get("rent"), filter.minPrice()));
                }
                if (filter.maxPrice() != null) {
                    predicates.add(cb.lessThanOrEqualTo(root.get("rent"), filter.maxPrice()));
                }
                if (filter.listingTypeId() != null) {
                    predicates.add(cb.equal(root.get("listingType").get("id"), filter.listingTypeId()));
                }
                if (filter.purpose() != null) {
                    predicates.add(cb.equal(root.get("purpose"), filter.purpose()));
                }
                if (filter.bookingMode() != null) {
                    predicates.add(cb.equal(root.get("bookingMode"), filter.bookingMode()));
                }
                if (filter.amenityIds() != null && !filter.amenityIds().isEmpty()) {
                    // Match listings that have ALL selected amenities
                    for (UUID amenityId : filter.amenityIds()) {
                        Subquery<UUID> sub = query.subquery(UUID.class);
                        Root<Listing> subRoot = sub.from(Listing.class);
                        Join<Object, Object> amenities = subRoot.join("amenities");
                        sub.select(subRoot.get("id"))
                                .where(
                                        cb.equal(subRoot.get("id"), root.get("id")),
                                        cb.equal(amenities.get("id"), amenityId));
                        predicates.add(cb.exists(sub));
                    }
                }
                if (hasRadius(filter) && centerPoint != null) {
                    Path<Object> coordinates = root.get("coordinates");
                    predicates.add(cb.isNotNull(coordinates));

                    Expression<Double> distanceMeters = cb.function(
                            "st_distancesphere",
                            Double.class,
                            coordinates,
                            cb.literal(centerPoint));
                    predicates.add(cb.le(distanceMeters, filter.radiusKm() * 1000.0d));
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static boolean hasRadius(ListingFilterRequest filter) {
        return filter != null
                && filter.latitude() != null
                && filter.longitude() != null
                && filter.radiusKm() != null
                && filter.radiusKm() > 0;
    }
}
