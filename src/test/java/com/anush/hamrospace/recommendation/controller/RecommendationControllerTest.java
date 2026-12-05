package com.anush.hamrospace.recommendation.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.anush.hamrospace.common.dto.response.PageResponse;
import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;
import com.anush.hamrospace.listing.dto.request.ListingFilterRequest;
import com.anush.hamrospace.recommendation.dto.RecommendedListingResponse;
import com.anush.hamrospace.recommendation.service.RecommendationService;

class RecommendationControllerTest {

    private RecommendationService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(RecommendationService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new RecommendationController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void homeRecommendationsPassModeFiltersAndPagination() throws Exception {
        when(service.getHomeRecommendations(any(), any(), any()))
                .thenReturn(PageResponse.<RecommendedListingResponse>builder()
                        .content(List.of())
                        .page(0)
                        .size(5)
                        .totalElements(0)
                        .totalPages(0)
                        .hasNext(false)
                        .hasPrevious(false)
                        .build());

        mockMvc.perform(get("/v1/recommendations/home")
                .param("mode", "nearest")
                .param("latitude", "27.7172")
                .param("longitude", "85.3240")
                .param("radiusKm", "5")
                .param("pageNumber", "0")
                .param("pageSize", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.content").isArray());

        ArgumentCaptor<ListingFilterRequest> filterCaptor = ArgumentCaptor.forClass(ListingFilterRequest.class);
        ArgumentCaptor<PaginationRequest> paginationCaptor = ArgumentCaptor.forClass(PaginationRequest.class);
        verify(service).getHomeRecommendations(eq("nearest"), filterCaptor.capture(), paginationCaptor.capture());

        assertThat(filterCaptor.getValue().latitude()).isEqualTo(27.7172);
        assertThat(filterCaptor.getValue().longitude()).isEqualTo(85.3240);
        assertThat(filterCaptor.getValue().radiusKm()).isEqualTo(5.0);
        assertThat(paginationCaptor.getValue().getPageSize()).isEqualTo(5);
    }

    @Test
    void incompleteCoordinatesAreRejectedBeforeServiceCall() throws Exception {
        mockMvc.perform(get("/v1/recommendations/home")
                .param("mode", "nearest")
                .param("latitude", "27.7172"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).getHomeRecommendations(any(), any(), any());
    }
}
