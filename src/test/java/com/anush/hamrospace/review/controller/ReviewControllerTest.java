package com.anush.hamrospace.review.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.anush.hamrospace.common.pagination.PaginationRequest;
import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;
import com.anush.hamrospace.review.dto.request.ReviewCreateRequest;
import com.anush.hamrospace.review.dto.response.ReviewResponse;
import com.anush.hamrospace.review.service.ReviewService;

class ReviewControllerTest {

    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final UUID LISTING_ID = UUID.randomUUID();
    private static final UUID REVIEW_ID = UUID.randomUUID();

    private ReviewService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(ReviewService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new ReviewController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createReviewWithValidBodyReturnsOkAndDelegates() throws Exception {
        String body = """
                {
                  "bookingId": "%s",
                  "listingId": "%s",
                  "rating": 5,
                  "comment": "Great place"
                }
                """.formatted(BOOKING_ID, LISTING_ID);

        mockMvc.perform(post("/v1/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<ReviewCreateRequest> captor = ArgumentCaptor.forClass(ReviewCreateRequest.class);
        verify(service).createReview(captor.capture());
        assertThat(captor.getValue().bookingId()).isEqualTo(BOOKING_ID);
        assertThat(captor.getValue().listingId()).isEqualTo(LISTING_ID);
        assertThat(captor.getValue().rating()).isEqualTo(5);
        assertThat(captor.getValue().comment()).isEqualTo("Great place");
    }

    @Test
    void createReviewWithRatingOnlyAndNoCommentReturnsOk() throws Exception {
        when(service.createReview(any(ReviewCreateRequest.class))).thenReturn(ratingOnlyResponse(null));

        mockMvc.perform(post("/v1/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "bookingId": "%s",
                          "listingId": "%s",
                          "rating": 5
                        }
                        """.formatted(BOOKING_ID, LISTING_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Review created successfully"))
                .andExpect(jsonPath("$.data.rating").value(5));

        ArgumentCaptor<ReviewCreateRequest> captor = ArgumentCaptor.forClass(ReviewCreateRequest.class);
        verify(service).createReview(captor.capture());
        assertThat(captor.getValue().rating()).isEqualTo(5);
        assertThat(captor.getValue().comment()).isNull();
    }

    @Test
    void createReviewWithBlankCommentReturnsOk() throws Exception {
        when(service.createReview(any(ReviewCreateRequest.class))).thenReturn(ratingOnlyResponse("   "));

        mockMvc.perform(post("/v1/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "bookingId": "%s",
                          "listingId": "%s",
                          "rating": 4,
                          "comment": "   "
                        }
                        """.formatted(BOOKING_ID, LISTING_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.comment").value("   "));

        ArgumentCaptor<ReviewCreateRequest> captor = ArgumentCaptor.forClass(ReviewCreateRequest.class);
        verify(service).createReview(captor.capture());
        assertThat(captor.getValue().comment()).isEqualTo("   ");
    }

    @Test
    void createReviewWithExplicitlyNullCommentReturnsOk() throws Exception {
        when(service.createReview(any(ReviewCreateRequest.class))).thenReturn(ratingOnlyResponse(null));

        mockMvc.perform(post("/v1/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "bookingId": "%s",
                          "listingId": "%s",
                          "rating": 3,
                          "comment": null
                        }
                        """.formatted(BOOKING_ID, LISTING_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<ReviewCreateRequest> captor = ArgumentCaptor.forClass(ReviewCreateRequest.class);
        verify(service).createReview(captor.capture());
        assertThat(captor.getValue().rating()).isEqualTo(3);
        assertThat(captor.getValue().comment()).isNull();
    }

    @Test
    void createReviewStillRejectsCommentLongerThanTwoThousandCharacters() throws Exception {
        String tooLongComment = "x".repeat(2001);

        mockMvc.perform(post("/v1/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {
                          "bookingId": "%s",
                          "listingId": "%s",
                          "rating": 5,
                          "comment": "%s"
                        }
                        """.formatted(BOOKING_ID, LISTING_ID, tooLongComment)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).createReview(any());
    }

    @Test
    void createReviewWithInvalidRatingReturnsValidationFailed() throws Exception {
        String body = """
                {
                  "bookingId": "%s",
                  "listingId": "%s",
                  "rating": 6,
                  "comment": "Great place"
                }
                """.formatted(BOOKING_ID, LISTING_ID);

        mockMvc.perform(post("/v1/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).createReview(any());
    }

    @Test
    void createReviewWithMissingBodyFieldsReturnsValidationFailed() throws Exception {
        mockMvc.perform(post("/v1/reviews")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"comment\":\"Great place\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).createReview(any());
    }

    @Test
    void getListingReviewsPassesPathVariableAndPagination() throws Exception {
        mockMvc.perform(get("/v1/reviews/listing/{listingId}", LISTING_ID)
                .param("pageSize", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).getListingReviews(eq(LISTING_ID), any(PaginationRequest.class));
    }

    private static ReviewResponse ratingOnlyResponse(String comment) {
        return new ReviewResponse(REVIEW_ID, LISTING_ID, UUID.randomUUID(), null, 5, comment, false, null);
    }
}
