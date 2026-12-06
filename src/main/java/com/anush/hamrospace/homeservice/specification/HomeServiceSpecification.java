package com.anush.hamrospace.homeservice.specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.locationtech.jts.geom.Point;
import org.springframework.data.jpa.domain.Specification;

import com.anush.hamrospace.homeservice.entity.HomeService;
import com.anush.hamrospace.homeservice.entity.HomeServiceStatus;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;

public final class HomeServiceSpecification {

    private HomeServiceSpecification() {}

    public static Specification<HomeService> buildPublicSpecification(UUID categoryId, String city, String q,
            Point centerPoint, Double radiusKm) {
        return (root, query, cb) -> {
            if (query != null && Long.class != query.getResultType()) {
                query.distinct(true);
            }

            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));
            predicates.add(cb.isTrue(root.get("active")));
            predicates.add(cb.equal(root.get("approvalStatus"), HomeServiceStatus.APPROVED));

            // category must be active and not deleted
            predicates.add(cb.isNull(root.get("category").get("deletedAt")));
            predicates.add(cb.isTrue(root.get("category").get("active")));

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (city != null && !city.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("city")), city.trim().toLowerCase(Locale.ROOT)));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("servicesOffered"), "")), pattern),
                        cb.like(cb.lower(root.get("category").get("name")), pattern)));
            }

            if (radiusKm != null && radiusKm > 0 && centerPoint != null) {
                Path<Object> coordinates = root.get("location");
                predicates.add(cb.isNotNull(coordinates));
                Expression<Double> distanceMeters = cb.function(
                        "st_distancesphere",
                        Double.class,
                        coordinates,
                        cb.literal(centerPoint));
                predicates.add(cb.le(distanceMeters, radiusKm * 1000.0d));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<HomeService> buildAdminSpecification(UUID categoryId, Boolean active,
            com.anush.hamrospace.homeservice.entity.HomeServiceStatus status, String q) {
        return (root, query, cb) -> {
            if (query != null && Long.class != query.getResultType()) {
                query.distinct(true);
            }
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));

            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (active != null) {
                predicates.add(cb.equal(root.get("active"), active));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("approvalStatus"), status));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("city"), "")), pattern),
                        cb.like(cb.lower(root.get("category").get("name")), pattern)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
