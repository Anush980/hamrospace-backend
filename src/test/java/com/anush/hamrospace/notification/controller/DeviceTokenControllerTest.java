package com.anush.hamrospace.notification.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

import com.anush.hamrospace.core.exception.handler.GlobalExceptionHandler;
import com.anush.hamrospace.notification.dto.request.DeviceTokenRegisterRequest;
import com.anush.hamrospace.notification.service.DeviceTokenService;

class DeviceTokenControllerTest {

    private DeviceTokenService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(DeviceTokenService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new DeviceTokenController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void registerDelegatesToService() throws Exception {
        mockMvc.perform(post("/v1/notifications/devices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token":"fcm-token-123","platform":"ANDROID"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).register(any(DeviceTokenRegisterRequest.class));
    }

    @Test
    void unregisterDelegatesToService() throws Exception {
        mockMvc.perform(delete("/v1/notifications/devices").param("token", "fcm-token-123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        verify(service).unregister("fcm-token-123");
    }
}
