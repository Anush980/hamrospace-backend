package com.anush.hamrospace.user.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;
import com.anush.hamrospace.user.service.ProfileService;

class ProfileControllerTest {

    private ProfileService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(ProfileService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new ProfileController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void updateRejectsOverlongFullNameWithBadRequest() throws Exception {
        String longName = "A".repeat(300);
        mockMvc.perform(patch("/v1/profile/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"" + longName + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
