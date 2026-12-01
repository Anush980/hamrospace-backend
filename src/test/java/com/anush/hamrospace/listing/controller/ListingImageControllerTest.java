package com.anush.hamrospace.listing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.core.exception.http.ResourceNotFoundException;
import com.anush.hamrospace.core.exception.http.UnauthorizedAccessException;
import com.anush.hamrospace.listing.dto.request.ListingImagePresignRequest;
import com.anush.hamrospace.listing.dto.request.ListingImageSyncRequest;
import com.anush.hamrospace.listing.dto.response.ListingImagePresignResponse;
import com.anush.hamrospace.listing.dto.response.ListingImageResponse;
import com.anush.hamrospace.listing.service.ListingImageService;

class ListingImageControllerTest {

    private static final UUID LISTING_ID = UUID.randomUUID();
    private static final String KEY_A = "listings/" + LISTING_ID + "/a.jpg";
    private static final String KEY_B = "listings/" + LISTING_ID + "/b.jpg";

    private ListingImageService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(ListingImageService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new ListingImageController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    // ── POST /v1/listings/{id}/images/presign ────────────────────────────────

    @Test
    void presignReturnsUploadUrlsAndPublicUrls() throws Exception {
        when(service.generatePresignUrls(eq(LISTING_ID), any(ListingImagePresignRequest.class)))
                .thenReturn(new ListingImagePresignResponse(List.of(
                        new ListingImagePresignResponse.PresignedFileDto(
                                "a.jpg", KEY_A, "https://upload.example.com/a.jpg",
                                "https://cdn.example.com/" + KEY_A))));

        mockMvc.perform(post("/v1/listings/{id}/images/presign", LISTING_ID)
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

        ArgumentCaptor<ListingImagePresignRequest> captor = ArgumentCaptor.forClass(ListingImagePresignRequest.class);
        verify(service).generatePresignUrls(eq(LISTING_ID), captor.capture());
        assertThat(captor.getValue().files().get(0).fileName()).isEqualTo("a.jpg");
        assertThat(captor.getValue().files().get(0).contentType()).isEqualTo("image/jpeg");
        assertThat(captor.getValue().files().get(0).size()).isEqualTo(1024L);
    }

    @Test
    void presignRejectsEmptyFileListBeforeCallingService() throws Exception {
        mockMvc.perform(post("/v1/listings/{id}/images/presign", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"files\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).generatePresignUrls(any(), any());
    }

    @Test
    void presignRejectsNonImageContentType() throws Exception {
        mockMvc.perform(post("/v1/listings/{id}/images/presign", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"files\":[{\"fileName\":\"a.pdf\",\"contentType\":\"application/pdf\",\"size\":1024}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).generatePresignUrls(any(), any());
    }

    @Test
    void presignRejectsBlankFileNameAndNonPositiveSize() throws Exception {
        mockMvc.perform(post("/v1/listings/{id}/images/presign", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"files\":[{\"fileName\":\"\",\"contentType\":\"image/png\",\"size\":0}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(org.hamcrest.Matchers.containsInAnyOrder(
                        "files[0].fileName", "files[0].size")));

        verify(service, never()).generatePresignUrls(any(), any());
    }

    @Test
    void presignRejectsMoreThanTenFiles() throws Exception {
        String files = IntStream.range(0, 11)
                .mapToObj(i -> "{\"fileName\":\"file" + i + ".jpg\",\"contentType\":\"image/jpeg\",\"size\":1024}")
                .collect(Collectors.joining(","));

        mockMvc.perform(post("/v1/listings/{id}/images/presign", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"files\":[" + files + "]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).generatePresignUrls(any(), any());
    }

    @Test
    void presignPropagatesServiceErrors() throws Exception {
        when(service.generatePresignUrls(eq(LISTING_ID), any(ListingImagePresignRequest.class)))
                .thenThrow(new ResourceNotFoundException("Listing not found"));

        mockMvc.perform(post("/v1/listings/{id}/images/presign", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"files\":[{\"fileName\":\"a.jpg\",\"contentType\":\"image/jpeg\",\"size\":1024}]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    // ── PUT /v1/listings/{id}/images/sync ────────────────────────────────────

    @Test
    void syncReturnsCoverAndOrderedGalleryWithDisplayOrders() throws Exception {
        UUID firstImageId = UUID.randomUUID();
        UUID secondImageId = UUID.randomUUID();
        when(service.syncListingImages(eq(LISTING_ID), any(ListingImageSyncRequest.class)))
                .thenReturn(new ListingImageResponse("https://cdn.example.com/" + KEY_B, List.of(
                        new ListingImageResponse.ListingImageDto(firstImageId, KEY_B,
                                "https://cdn.example.com/" + KEY_B, "Cover", 0),
                        new ListingImageResponse.ListingImageDto(secondImageId, KEY_A,
                                "https://cdn.example.com/" + KEY_A, "Photo 2", 1))));

        mockMvc.perform(put("/v1/listings/{id}/images/sync", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"objectKeys\":[\"" + KEY_B + "\",\"" + KEY_A + "\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Listing images synced successfully"))
                .andExpect(jsonPath("$.data.coverImageUrl").value("https://cdn.example.com/" + KEY_B))
                .andExpect(jsonPath("$.data.listingImages[0].id").value(firstImageId.toString()))
                .andExpect(jsonPath("$.data.listingImages[0].objectKey").value(KEY_B))
                .andExpect(jsonPath("$.data.listingImages[0].publicUrl")
                        .value("https://cdn.example.com/" + KEY_B))
                .andExpect(jsonPath("$.data.listingImages[0].altText").value("Cover"))
                .andExpect(jsonPath("$.data.listingImages[0].displayOrder").value(0))
                .andExpect(jsonPath("$.data.listingImages[1].objectKey").value(KEY_A))
                .andExpect(jsonPath("$.data.listingImages[1].displayOrder").value(1));

        ArgumentCaptor<ListingImageSyncRequest> captor = ArgumentCaptor.forClass(ListingImageSyncRequest.class);
        verify(service).syncListingImages(eq(LISTING_ID), captor.capture());
        assertThat(captor.getValue().objectKeys()).containsExactly(KEY_B, KEY_A);
    }

    @Test
    void syncAcceptsEmptyGallerySoEveryImageCanBeDeleted() throws Exception {
        when(service.syncListingImages(eq(LISTING_ID), any(ListingImageSyncRequest.class)))
                .thenReturn(new ListingImageResponse(null, List.of()));

        mockMvc.perform(put("/v1/listings/{id}/images/sync", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"objectKeys\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.coverImageUrl").doesNotExist())
                .andExpect(jsonPath("$.data.listingImages").isEmpty());

        ArgumentCaptor<ListingImageSyncRequest> captor = ArgumentCaptor.forClass(ListingImageSyncRequest.class);
        verify(service).syncListingImages(eq(LISTING_ID), captor.capture());
        assertThat(captor.getValue().objectKeys()).isEmpty();
    }

    @Test
    void syncRejectsNullOrBlankObjectKeys() throws Exception {
        mockMvc.perform(put("/v1/listings/{id}/images/sync", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"objectKeys\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(put("/v1/listings/{id}/images/sync", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"objectKeys\":[\"" + KEY_A + "\",\"  \"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        verify(service, never()).syncListingImages(any(), any());
    }

    @Test
    void syncPropagatesBadRequestAndUnauthorizedErrors() throws Exception {
        when(service.syncListingImages(eq(LISTING_ID), any(ListingImageSyncRequest.class)))
                .thenThrow(new BadRequestException("Duplicate object key in gallery sync request: " + KEY_A))
                .thenThrow(new UnauthorizedAccessException("You do not have permission to modify images"));

        mockMvc.perform(put("/v1/listings/{id}/images/sync", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"objectKeys\":[\"" + KEY_A + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(put("/v1/listings/{id}/images/sync", LISTING_ID)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"objectKeys\":[\"" + KEY_A + "\"]}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }
}
