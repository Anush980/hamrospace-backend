package com.anush.hamrospace.listing.specification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Point;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.enums.ListingStatus;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

@ExtendWith(MockitoExtension.class)
class ListingSpecificationTest {

    @Mock
    private CriteriaBuilder cb;

    @Test
    @SuppressWarnings("unchecked")
    void radiusFilterAddsDistancePredicateInMeters() {
        Root<Listing> root = mock(Root.class);
        Predicate combined = stubPublicSearchPredicates(root);
        Path<Object> coordinates = mock(Path.class);
        when(root.<Object>get("coordinates")).thenReturn(coordinates);
        Point center = center();
        Expression<Point> centerExpression = mock(Expression.class);
        Expression<Double> distance = mock(Expression.class);
        Predicate radiusPredicate = mock(Predicate.class);
        when(cb.isNotNull(coordinates)).thenReturn(mock(Predicate.class));
        when(cb.literal(center)).thenReturn(centerExpression);
        when(cb.function("st_distancesphere", Double.class, coordinates, centerExpression)).thenReturn(distance);
        when(cb.le(distance, 5000.0d)).thenReturn(radiusPredicate);

        ListingFilterRequest filter = new ListingFilterRequest(
                null, null, null, 27.7, 85.3, 5.0, null, null, null, null, null, null);

        Predicate result = ListingSpecification.buildSpecification(null, filter, center)
                .toPredicate(root, null, cb);

        assertThat(result).isSameAs(combined);
        verify(cb).isNotNull(coordinates);
        verify(cb).function("st_distancesphere", Double.class, coordinates, centerExpression);
        verify(cb).le(distance, 5000.0d);
    }

    @Test
    void radiusFilterIsIgnoredWhenCoordinatesAreMissing() {
        Root<Listing> root = mock(Root.class);
        Predicate combined = stubPublicSearchPredicates(root);
        ListingFilterRequest filter = new ListingFilterRequest(
                null, null, null, 27.7, 85.3, 5.0, null, null, null, null, null, null);

        Predicate result = ListingSpecification.buildSpecification(null, filter, null)
                .toPredicate(root, null, cb);

        assertThat(result).isSameAs(combined);
        verify(cb, never()).function(anyString(), eq(Double.class), any(), any());
        verify(cb, never()).le(any(), anyDouble());
    }

    @Test
    void noRadiusDoesNotAddDistancePredicate() {
        Root<Listing> root = mock(Root.class);
        Predicate combined = stubPublicSearchPredicates(root);
        ListingFilterRequest filter = new ListingFilterRequest(
                null, null, null, null, null, null, null, null, null, null, null, null);

        Predicate result = ListingSpecification.buildSpecification(null, filter, center())
                .toPredicate(root, null, cb);

        assertThat(result).isSameAs(combined);
        verify(cb, never()).function(anyString(), eq(Double.class), any(), any());
        verify(cb, never()).le(any(), anyDouble());
    }

    @Test
    void publicSearchExcludesRentedListings() {
        Root<Listing> root = mock(Root.class);
        stubPublicSearchPredicates(root);

        ListingSpecification.buildSpecification(null, null)
                .toPredicate(root, null, cb);

        verify(cb).notEqual(root.get("status"), ListingStatus.RENTED);
    }

    @SuppressWarnings("unchecked")
    private Predicate stubPublicSearchPredicates(Root<Listing> root) {
        Path<Object> deletedAt = mock(Path.class);
        Path<Boolean> active = mock(Path.class);
        Path<Boolean> available = mock(Path.class);
        when(root.<Object>get("deletedAt")).thenReturn(deletedAt);
        when(root.<Boolean>get("active")).thenReturn(active);
        when(root.<Boolean>get("available")).thenReturn(available);
        Path<Object> status = mock(Path.class);
        when(root.<Object>get("status")).thenReturn(status);
        when(cb.isNull(deletedAt)).thenReturn(mock(Predicate.class));
        when(cb.isTrue(active)).thenReturn(mock(Predicate.class));
        when(cb.isTrue(available)).thenReturn(mock(Predicate.class));
        when(cb.notEqual(status, ListingStatus.RENTED)).thenReturn(mock(Predicate.class));

        Predicate combined = mock(Predicate.class);
        when(cb.and(any(Predicate[].class))).thenReturn(combined);
        return combined;
    }

    private static Point center() {
        return new GeometryFactory().createPoint(new Coordinate(85.3, 27.7));
    }
}
