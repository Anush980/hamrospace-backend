package com.anush.hamrospace.admin.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;
import com.anush.hamrospace.listing.service.ListingMetadataService;

class AdminListingMetadataControllerTest {

    private static final UUID SPEC_ID = UUID.randomUUID();
    private static final UUID LINK_ID = UUID.randomUUID();
    private static final UUID TYPE_ID = UUID.randomUUID();

    private ListingMetadataService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(ListingMetadataService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminListingMetadataController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void updateSpecificationRouteIsNotAmbiguousWithSpecificationLinks() throws Exception {
        mockMvc.perform(patch("/v1/admin/listing-types/specifications/{id}", SPEC_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"bedrooms","name":"Bedrooms","inputType":"NUMBER"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).updateSpecification(eq(SPEC_ID), any());
    }

    @Test
    void disableSpecificationRouteIsNotAmbiguousWithSpecificationLinks() throws Exception {
        mockMvc.perform(delete("/v1/admin/listing-types/specifications/{id}", SPEC_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).disableSpecification(SPEC_ID);
    }

    @Test
    void updateSpecificationLinkUsesDedicatedLinkRoute() throws Exception {
        mockMvc.perform(patch("/v1/admin/listing-types/specification-links/{linkId}", LINK_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"listingTypeId":"%s","specificationId":"%s","required":true}
                                """.formatted(TYPE_ID, SPEC_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).updateSpecificationLink(eq(LINK_ID), any());
    }

    @Test
    void unlinkSpecificationUsesDedicatedLinkRoute() throws Exception {
        mockMvc.perform(delete("/v1/admin/listing-types/specification-links/{linkId}", LINK_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).unlinkSpecification(LINK_ID);
    }

    @Test
    void listTypeSpecificationsUsesTypeScopedRoute() throws Exception {
        mockMvc.perform(get("/v1/admin/listing-types/{id}/specifications", TYPE_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).getTypeSpecifications(TYPE_ID);
    }

    @Test
    void listTypeAmenitiesUsesTypeScopedRoute() throws Exception {
        mockMvc.perform(get("/v1/admin/listing-types/{id}/amenities", TYPE_ID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).getTypeAmenities(TYPE_ID);
    }
}
