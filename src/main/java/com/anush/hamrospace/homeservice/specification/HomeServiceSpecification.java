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
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;

public final class HomeServiceSpecification {

    private HomeServiceSpecification() {}

    public static Specification<HomeService> buildPublicSpecification(UUID categoryId, String city, String q,
            Point centerPoint, Double radiusKm) {
        return (root, query, cb) -> {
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

            Expression<Double> distanceMeters = null;
            if (centerPoint != null) {
                Path<Object> coordinates = root.get("location");
                distanceMeters = cb.function(
                        "st_distancesphere",
                        Double.class,
                        coordinates,
                        cb.literal(centerPoint));

                if (radiusKm != null && radiusKm > 0) {
                    predicates.add(cb.isNotNull(coordinates));
                    predicates.add(cb.le(distanceMeters, radiusKm * 1000.0d));
                }
            }

            // Ordering happens in the database alongside the PostGIS filter.
            // Count queries use a separate CriteriaQuery and must not be ordered.
            if (!isCountQuery(query)) {
                List<Order> orders = new ArrayList<>();
                if (distanceMeters != null) {
                    orders.add(cb.asc(distanceMeters));
                }
                orders.add(cb.desc(root.get("createdAt")));
                orders.add(cb.asc(root.get("id")));
                query.orderBy(orders);
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    public static Specification<HomeService> buildAdminSpecification(UUID categoryId, Boolean active,
            com.anush.hamrospace.homeservice.entity.HomeServiceStatus status, String q) {
        return (root, query, cb) -> {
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

    private static boolean isCountQuery(jakarta.persistence.criteria.CriteriaQuery<?> query) {
        return query == null
                || Long.class.equals(query.getResultType())
                || long.class.equals(query.getResultType());
    }
}
