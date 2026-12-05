package com.anush.hamrospace.notification.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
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
import com.anush.hamrospace.notification.dto.request.PromotionalNotificationRequest;
import com.anush.hamrospace.notification.service.NotificationService;

class AdminNotificationControllerTest {

    private NotificationService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(NotificationService.class);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new AdminNotificationController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void createPromotionalReturnsRecipientCount() throws Exception {
        when(service.createPromotional(any(PromotionalNotificationRequest.class))).thenReturn(12);

        mockMvc.perform(post("/v1/admin/notifications/promotional")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Holiday offer",
                                  "message": "Get 10% off this week.",
                                  "type": "PROMOTION",
                                  "audience": "ALL_USERS"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(12));

        verify(service).createPromotional(any(PromotionalNotificationRequest.class));
    }

    @Test
    void createPromotionalRejectsInvalidBody() throws Exception {
        mockMvc.perform(post("/v1/admin/notifications/promotional")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "",
                                  "message": "",
                                  "type": "PROMOTION",
                                  "audience": "ALL_USERS"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }
}
