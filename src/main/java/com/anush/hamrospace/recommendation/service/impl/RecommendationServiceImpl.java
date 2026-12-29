package com.anush.hamrospace.recommendation.service.impl;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.locationtech.jts.geom.Point;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.common.pagination.PaginationUtil;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.dto.response.PublicListingSummaryResponse;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.service.PublicListingSummaryAssembler;
import com.anush.hamrospace.listing.specification.ListingSpecification;
import com.anush.hamrospace.listing.util.SpatialUtils;
import com.anush.hamrospace.recommendation.algorithm.BestMatchScorer;
import com.anush.hamrospace.recommendation.algorithm.GeoDistance;
import com.anush.hamrospace.recommendation.algorithm.RecommendationMode;
import com.anush.hamrospace.recommendation.algorithm.ScoreBreakdown;
import com.anush.hamrospace.recommendation.config.RecommendationProperties;
import com.anush.hamrospace.recommendation.dto.RecommendedListingResponse;
import com.anush.hamrospace.recommendation.service.RecommendationService;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RecommendationServiceImpl implements RecommendationService {

    private final ListingRepository listingRepository;
    private final PublicListingSummaryAssembler publicSummaryAssembler;
    private final SpatialUtils spatialUtils;
    private final BestMatchScorer bestMatchScorer;
    private final RecommendationProperties properties;

    @Override
    public PageResponse<RecommendedListingResponse> getHomeRecommendations(String modeValue,
            ListingFilterRequest filterRequest,
            PaginationRequest paginationRequest) {

        RecommendationMode mode = RecommendationMode.fromValue(modeValue)
                .orElseThrow(() -> new BadRequestException(
                        "Unsupported recommendation mode: " + modeValue
                                + ". Use best_match, nearest or all."));

        ListingFilterRequest filter = filterRequest == null ? emptyFilter() : filterRequest;
        PaginationRequest pagination = paginationRequest == null ? new PaginationRequest() : paginationRequest;
        Pageable pageable = PaginationUtil.of(pagination);
        Point centerPoint = centerPoint(filter);

        return switch (mode) {
            case ALL -> allListings(filter, centerPoint, pageable);
            case BEST_MATCH -> bestMatch(filter, centerPoint, pageable);
            case NEAREST -> nearest(filter, centerPoint, pageable);
        };
    }

    private PageResponse<RecommendedListingResponse> allListings(ListingFilterRequest filter,
            Point centerPoint, Pageable pageable) {

        Specification<Listing> spec = ListingSpecification.buildSpecification(null, filter, centerPoint);
        Page<Listing> page = listingRepository.findAll(spec, pageable);
        List<PublicListingSummaryResponse> summaries = publicSummaryAssembler.toResponses(page.getContent());
        List<RecommendedListingResponse> content = summaries.stream()
                .map(listing -> new RecommendedListingResponse(listing, null, null, null))
                .toList();
        return PageResponse.<RecommendedListingResponse>builder()
                .content(content)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();
    }

    private PageResponse<RecommendedListingResponse> bestMatch(ListingFilterRequest filter,
            Point centerPoint, Pageable pageable) {

        Specification<Listing> spec = ListingSpecification.buildSpecification(null, filter, centerPoint);
        List<ScoredListing> scored = new ArrayList<>(listingRepository.findAll(spec).stream()
                .map(listing -> new ScoredListing(
                        listing,
                        bestMatchScorer.score(listing, filter.keyword(), centerPoint),
                        null))
                .toList());
        sortScored(scored, pageable, RecommendationServiceImpl::compareByScore);

        return toPageResponse(scored, pageable);
    }

    private PageResponse<RecommendedListingResponse> nearest(ListingFilterRequest filter,
            Point centerPoint, Pageable pageable) {

        if (centerPoint == null) {
            throw new BadRequestException("Latitude and longitude are required for nearest recommendations");
        }

        double radiusKm = filter.radiusKm() != null
                ? clamp(filter.radiusKm(), 0.1, 100.0)
                : clamp(properties.getNearestDefaultRadiusKm(), 0.1, 100.0);
        ListingFilterRequest nearestFilter = filter.withRadiusKm(radiusKm);

        Specification<Listing> spec = ListingSpecification.buildSpecification(null, nearestFilter, centerPoint);
        List<ScoredListing> scored = new ArrayList<>(listingRepository.findAll(spec).stream()
                .map(listing -> new ScoredListing(
                        listing,
                        bestMatchScorer.score(listing, nearestFilter.keyword(), centerPoint),
                        GeoDistance.km(listing.getCoordinates(), centerPoint)))
                .filter(item -> item.distanceKm() != null)
                .toList());
        sortScored(scored, pageable, RecommendationServiceImpl::compareByDistance);

        return toPageResponse(scored, pageable);
    }

    /**
     * The ranking mode decides the default order. A client can override it with
     * {@code sortBy=rent&sortDirection=asc|desc}, which the search UI uses for the
     * price sort toggle. Other sort fields are ignored so ranking stays stable.
     */
    private static void sortScored(List<ScoredListing> scored, Pageable pageable,
            Comparator<ScoredListing> defaultOrder) {

        Sort.Order priceOrder = pageable.getSort().getOrderFor("rent");
        if (priceOrder == null) {
            scored.sort(defaultOrder);
            return;
        }

        Comparator<BigDecimal> priceOrderComparator = priceOrder.isAscending()
                ? Comparator.nullsLast(Comparator.naturalOrder())
                : Comparator.nullsLast(Comparator.reverseOrder());

        scored.sort(Comparator
                .comparing((ScoredListing item) -> item.listing().getRent(), priceOrderComparator)
                .thenComparing(defaultOrder));
    }

    private PageResponse<RecommendedListingResponse> toPageResponse(List<ScoredListing> scored, Pageable pageable) {
        int from = (int) Math.min(pageable.getOffset(), scored.size());
        int to = Math.min(from + pageable.getPageSize(), scored.size());

        List<ScoredListing> selected = scored.subList(from, to);
        List<PublicListingSummaryResponse> summaries = publicSummaryAssembler
                .toResponses(selected.stream().map(ScoredListing::listing).toList());
        List<RecommendedListingResponse> content = new ArrayList<>(selected.size());
        for (int i = 0; i < selected.size(); i++) {
            ScoredListing scoredItem = selected.get(i);
            content.add(new RecommendedListingResponse(
                    summaries.get(i),
                    scoredItem.breakdown().total(),
                    scoredItem.distanceKm(),
                    scoredItem.breakdown()));
        }

        Page<RecommendedListingResponse> page = new PageImpl<>(content, pageable, scored.size());
        return PageResponse.from(page);
    }

    private static int compareByScore(ScoredListing first, ScoredListing second) {
        int byScore = Double.compare(second.breakdown().total(), first.breakdown().total());
        if (byScore != 0) {
            return byScore;
        }
        return compareByCreatedAtThenId(first.listing(), second.listing());
    }

    private static int compareByDistance(ScoredListing first, ScoredListing second) {
        int byDistance = Double.compare(first.distanceKm(), second.distanceKm());
        if (byDistance != 0) {
            return byDistance;
        }
        int byScore = Double.compare(second.breakdown().total(), first.breakdown().total());
        if (byScore != 0) {
            return byScore;
        }
        return compareByCreatedAtThenId(first.listing(), second.listing());
    }

    private static int compareByCreatedAtThenId(Listing first, Listing second) {
        int byCreatedAt = compareCreatedAtDesc(first.getCreatedAt(), second.getCreatedAt());
        if (byCreatedAt != 0) {
            return byCreatedAt;
        }
        return Comparator.nullsLast(Comparator.<UUID>naturalOrder())
                .compare(first.getId(), second.getId());
    }

    private static int compareCreatedAtDesc(Instant first, Instant second) {
        if (first == null && second == null) {
            return 0;
        }
        if (first == null) {
            return 1;
        }
        if (second == null) {
            return -1;
        }
        return second.compareTo(first);
    }

    private Point centerPoint(ListingFilterRequest filter) {
        if (filter == null || filter.latitude() == null || filter.longitude() == null) {
            return null;
        }
        return spatialUtils.createPoint(filter.latitude(), filter.longitude());
    }

    private static ListingFilterRequest emptyFilter() {
        return new ListingFilterRequest(null, null, null, null, null, null,
                null, null, null, null, null, null);
    }

    private static double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(min, value));
    }

    private record ScoredListing(Listing listing, ScoreBreakdown breakdown, Double distanceKm) {
    }
}
