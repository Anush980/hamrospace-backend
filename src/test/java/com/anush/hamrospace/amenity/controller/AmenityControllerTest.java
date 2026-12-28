package com.anush.hamrospace.amenity.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import java.util.UUID;

import com.anush.hamrospace.amenity.dto.response.AmenityResponse;
import com.anush.hamrospace.amenity.service.AmenityService;
import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;

class AmenityControllerTest {

    private AmenityService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(AmenityService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new AmenityController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createRejectsMissingNameWithBadRequest() throws Exception {
        mockMvc.perform(post("/v1/amenities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void createRejectsBlankNameWithBadRequest() throws Exception {
        mockMvc.perform(post("/v1/amenities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void listRejectsPageSizeAboveMaximum() throws Exception {
        mockMvc.perform(get("/v1/amenities").param("pageSize", "500"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void toggleActiveReturnsApiResponseEnvelope() throws Exception {
        UUID id = UUID.randomUUID();
        when(service.toggleActiveStatus(id))
                .thenReturn(new AmenityResponse(id, "Balcony", null, null, false, true));

        mockMvc.perform(patch("/v1/amenities/{id}/toggle-active", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.name").value("Balcony"));
    }

    @Test
    void createRejectsNameLongerThanColumnLimitWithBadRequest() throws Exception {
        String longName = "Z".repeat(250);
        mockMvc.perform(post("/v1/amenities")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + longName + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
