package com.anush.hamrospace.recommendation.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.listing.dto.response.PublicListingSummaryResponse;
import com.anush.hamrospace.listing.entity.Listing;
import com.anush.hamrospace.listing.repository.ListingRepository;
import com.anush.hamrospace.listing.service.PublicListingSummaryAssembler;
import com.anush.hamrospace.listing.util.SpatialUtils;
import com.anush.hamrospace.recommendation.algorithm.BestMatchScorer;
import com.anush.hamrospace.recommendation.algorithm.ScoreBreakdown;
import com.anush.hamrospace.recommendation.config.RecommendationProperties;
import com.anush.hamrospace.recommendation.dto.RecommendedListingResponse;

@ExtendWith(MockitoExtension.class)
class RecommendationServiceImplTest {

    @Mock
    private ListingRepository listingRepository;
    @Mock
    private PublicListingSummaryAssembler publicSummaryAssembler;
    @Mock
    private BestMatchScorer bestMatchScorer;

    private RecommendationServiceImpl service;
    private SpatialUtils spatialUtils;
    private RecommendationProperties properties;

    @BeforeEach
    void setUp() {
        spatialUtils = new SpatialUtils();
        properties = new RecommendationProperties();
        service = new RecommendationServiceImpl(
                listingRepository, publicSummaryAssembler, spatialUtils, bestMatchScorer, properties);
    }

    @Test
    void allModeReturnsUnscoredListingsUsingNormalPage() {
        Listing listing = listing();
        PublicListingSummaryResponse summary = org.mockito.Mockito.mock(PublicListingSummaryResponse.class);
        when(publicSummaryAssembler.toResponses(List.of(listing))).thenReturn(List.of(summary));
        when(listingRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenAnswer(invocation -> new PageImpl<>(List.of(listing), invocation.getArgument(1), 1));

        PageResponse<RecommendedListingResponse> result = service.getHomeRecommendations(
                "all", emptyFilter(), pagination(0, 10));

        assertThat(result.getContent()).hasSize(1);
        RecommendedListingResponse item = result.getContent().get(0);
        assertThat(item.listing()).isSameAs(summary);
        assertThat(item.score()).isNull();
        assertThat(item.distanceKm()).isNull();
        assertThat(item.breakdown()).isNull();
        assertThat(result.getTotalElements()).isEqualTo(1);
    }

    @Test
    void bestMatchModeSortsByWeightedScoreAndPaginates() {
        Listing low = listing();
        Listing high = listing();
        PublicListingSummaryResponse highSummary = org.mockito.Mockito.mock(PublicListingSummaryResponse.class);
        when(publicSummaryAssembler.toResponses(List.of(high))).thenReturn(List.of(highSummary));
        when(bestMatchScorer.score(eq(low), isNull(), isNull())).thenReturn(breakdown(0.2));
        when(bestMatchScorer.score(eq(high), isNull(), isNull())).thenReturn(breakdown(0.9));
        when(listingRepository.findAll(any(Specification.class))).thenReturn(List.of(low, high));

        PageResponse<RecommendedListingResponse> result = service.getHomeRecommendations(
                "best_match", emptyFilter(), pagination(0, 1));

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).listing()).isSameAs(highSummary);
        assertThat(result.getContent().get(0).score()).isEqualTo(0.9);
        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getTotalPages()).isEqualTo(2);
    }

    @Test
    void bestMatchModeCanSortByPriceAscending() {
        Listing expensive = listing();
        expensive.setRent(BigDecimal.valueOf(30000));
        Listing cheap = listing();
        cheap.setRent(BigDecimal.valueOf(9000));

        PublicListingSummaryResponse cheapSummary = org.mockito.Mockito.mock(PublicListingSummaryResponse.class);
        PublicListingSummaryResponse expensiveSummary = org.mockito.Mockito.mock(PublicListingSummaryResponse.class);
        when(publicSummaryAssembler.toResponses(List.of(cheap, expensive))).thenReturn(List.of(cheapSummary, expensiveSummary));
        when(bestMatchScorer.score(any(Listing.class), any(), any())).thenReturn(breakdown(0.5));
        when(listingRepository.findAll(any(Specification.class))).thenReturn(List.of(expensive, cheap));

        PageResponse<RecommendedListingResponse> result = service.getHomeRecommendations(
                "best_match", emptyFilter(), pagination(0, 10, "rent", "asc"));

        assertThat(result.getContent()).extracting(RecommendedListingResponse::listing)
                .containsExactly(cheapSummary, expensiveSummary);
    }

    @Test
    void bestMatchModeCanSortByPriceDescending() {
        Listing expensive = listing();
        expensive.setRent(BigDecimal.valueOf(30000));
        Listing cheap = listing();
        cheap.setRent(BigDecimal.valueOf(9000));

        PublicListingSummaryResponse cheapSummary = org.mockito.Mockito.mock(PublicListingSummaryResponse.class);
        PublicListingSummaryResponse expensiveSummary = org.mockito.Mockito.mock(PublicListingSummaryResponse.class);
        when(publicSummaryAssembler.toResponses(List.of(expensive, cheap))).thenReturn(List.of(expensiveSummary, cheapSummary));
        when(bestMatchScorer.score(any(Listing.class), any(), any())).thenReturn(breakdown(0.5));
        when(listingRepository.findAll(any(Specification.class))).thenReturn(List.of(cheap, expensive));

        PageResponse<RecommendedListingResponse> result = service.getHomeRecommendations(
                "best_match", emptyFilter(), pagination(0, 10, "rent", "desc"));

        assertThat(result.getContent()).extracting(RecommendedListingResponse::listing)
                .containsExactly(expensiveSummary, cheapSummary);
    }

    @Test
    void nearestModeRequiresCoordinates() {
        assertThatThrownBy(() -> service.getHomeRecommendations(
                "nearest", emptyFilter(), pagination(0, 10)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Latitude and longitude");

        verify(listingRepository, never()).findAll(any(Specification.class));
    }

    @Test
    void nearestModeOrdersByDistance() {
        Listing near = listing();
        near.setCoordinates(spatialUtils.createPoint(27.7172, 85.3240));
        Listing far = listing();
        far.setCoordinates(spatialUtils.createPoint(27.8, 85.4));

        PublicListingSummaryResponse nearSummary = org.mockito.Mockito.mock(PublicListingSummaryResponse.class);
        PublicListingSummaryResponse farSummary = org.mockito.Mockito.mock(PublicListingSummaryResponse.class);
        when(publicSummaryAssembler.toResponses(List.of(near, far))).thenReturn(List.of(nearSummary, farSummary));
        when(bestMatchScorer.score(any(Listing.class), any(), any())).thenReturn(breakdown(0.5));
        when(listingRepository.findAll(any(Specification.class))).thenReturn(List.of(far, near));

        PageResponse<RecommendedListingResponse> result = service.getHomeRecommendations(
                "nearest", filter(27.7172, 85.3240, null), pagination(0, 10));

        assertThat(result.getContent()).hasSize(2);
        assertThat(result.getContent().get(0).listing()).isSameAs(nearSummary);
        assertThat(result.getContent().get(0).distanceKm()).isZero();
        assertThat(result.getContent().get(1).listing()).isSameAs(farSummary);
        assertThat(result.getContent().get(1).distanceKm()).isGreaterThan(0.0);
    }

    @Test
    void unknownModeIsRejected() {
        assertThatThrownBy(() -> service.getHomeRecommendations(
                "trending", emptyFilter(), pagination(0, 10)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported recommendation mode");
    }

    private ScoreBreakdown breakdown(double total) {
        return new ScoreBreakdown(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, total);
    }

    private Listing listing() {
        Listing listing = new Listing();
        listing.setId(UUID.randomUUID());
        listing.setCreatedAt(Instant.now());
        listing.setAverageRating(BigDecimal.ZERO);
        listing.setReviewCount(0);
        return listing;
    }

    private ListingFilterRequest emptyFilter() {
        return new ListingFilterRequest(null, null, null, null, null, null,
                null, null, null, null, null, null);
    }

    private ListingFilterRequest filter(Double latitude, Double longitude, Double radiusKm) {
        return new ListingFilterRequest(null, null, null, latitude, longitude, radiusKm,
                null, null, null, null, null, null);
    }

    private PaginationRequest pagination(int page, int size) {
        PaginationRequest request = new PaginationRequest();
        request.setPageNumber(page);
        request.setPageSize(size);
        return request;
    }

    private PaginationRequest pagination(int page, int size, String sortBy, String sortDirection) {
        PaginationRequest request = pagination(page, size);
        request.setSortBy(sortBy);
        request.setSortDirection(sortDirection);
        return request;
    }
}
