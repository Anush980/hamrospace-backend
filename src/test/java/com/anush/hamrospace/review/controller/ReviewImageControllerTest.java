package com.anush.hamrospace.review.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;
import com.anush.hamrospace.core.exception.http.ConflictException;
import com.anush.hamrospace.review.dto.request.ReviewImagePresignRequest;
import com.anush.hamrospace.review.dto.response.ReviewImagePresignResponse;
import com.anush.hamrospace.review.service.ReviewImageService;

class ReviewImageControllerTest {

    private static final UUID BOOKING_ID = UUID.randomUUID();
    private static final String KEY_A = "reviews/" + BOOKING_ID + "/a.jpg";

    private ReviewImageService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(ReviewImageService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new ReviewImageController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void presignReturnsUploadAndPublicUrls() throws Exception {
        when(service.generatePresignUrls(eq(BOOKING_ID), any(ReviewImagePresignRequest.class)))
                .thenReturn(new ReviewImagePresignResponse(List.of(
                        new ReviewImagePresignResponse.PresignedFileDto(
                                "a.jpg", KEY_A, "https://upload.example.com/a.jpg",
                                "https://cdn.example.com/" + KEY_A))));

        mockMvc.perform(post("/v1/reviews/{bookingId}/images/presign", BOOKING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"files":[{"fileName":"a.jpg","contentType":"image/jpeg","size":1024}]}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Presigned upload URLs generated successfully"))
                .andExpect(jsonPath("$.data.files[0].fileName").value("a.jpg"))
                .andExpect(jsonPath("$.data.files[0].objectKey").value(KEY_A))
                .andExpect(jsonPath("$.data.files[0].uploadUrl").value("https://upload.example.com/a.jpg"))
                .andExpect(jsonPath("$.data.files[0].publicUrl").value("https://cdn.example.com/" + KEY_A));

        ArgumentCaptor<ReviewImagePresignRequest> captor = ArgumentCaptor.forClass(ReviewImagePresignRequest.class);
        verify(service).generatePresignUrls(eq(BOOKING_ID), captor.capture());
        assertThat(captor.getValue().files().get(0).fileName()).isEqualTo("a.jpg");
        assertThat(captor.getValue().files().get(0).contentType()).isEqualTo("image/jpeg");
        assertThat(captor.getValue().files().get(0).size()).isEqualTo(1024L);
    }

    @Test
    void presignRejectsEmptyFileListBeforeCallingService() throws Exception {
        mockMvc.perform(post("/v1/reviews/{bookingId}/images/presign", BOOKING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"files\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).generatePresignUrls(any(), any());
    }

    @Test
    void presignRejectsNonImageContentType() throws Exception {
        mockMvc.perform(post("/v1/reviews/{bookingId}/images/presign", BOOKING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"files\":[{\"fileName\":\"a.pdf\",\"contentType\":\"application/pdf\",\"size\":1024}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).generatePresignUrls(any(), any());
    }

    @Test
    void presignRejectsMoreThanThreeFiles() throws Exception {
        String files = IntStream.range(0, 4)
                .mapToObj(i -> "{\"fileName\":\"file" + i + ".jpg\",\"contentType\":\"image/jpeg\",\"size\":1024}")
                .collect(Collectors.joining(","));

        mockMvc.perform(post("/v1/reviews/{bookingId}/images/presign", BOOKING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"files\":[" + files + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).generatePresignUrls(any(), any());
    }

    @Test
    void presignPropagatesServiceErrors() throws Exception {
        when(service.generatePresignUrls(eq(BOOKING_ID), any(ReviewImagePresignRequest.class)))
                .thenThrow(new ConflictException("Only completed bookings can be reviewed"));

        mockMvc.perform(post("/v1/reviews/{bookingId}/images/presign", BOOKING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"files\":[{\"fileName\":\"a.jpg\",\"contentType\":\"image/jpeg\",\"size\":1024}]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("CONFLICT_ERROR"));
    }
}
