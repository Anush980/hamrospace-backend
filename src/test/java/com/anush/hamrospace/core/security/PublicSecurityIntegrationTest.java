package com.anush.hamrospace.core.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.anush.hamrospace.support.IntegrationTestBeans;

/**
 * Real security-filter-chain checks for public endpoints:
 * H7 (anonymous home-service templates) and L1 (malformed listing id -> 400,
 * not 401), while keeping authenticated endpoints protected.
 */
@SpringBootTest
@ActiveProfiles("it")
@Import(IntegrationTestBeans.class)
class PublicSecurityIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void anonymousCanListHomeServiceTemplates() throws Exception {
        mockMvc.perform(get("/v1/home-services/templates"))
                .andExpect(status().isOk());
    }

    @Test
    void malformedListingIdReturnsBadRequestNotUnauthorized() throws Exception {
        mockMvc.perform(get("/v1/listings/not-a-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void myListingsStillRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/v1/listings/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void amenityCreateRejectsNonAdminWithInvalidBodyAsForbidden() throws Exception {
        mockMvc.perform(post("/v1/amenities")
                        .with(user("plain").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void amenityUpdateRejectsNonAdminWithInvalidBodyAsForbidden() throws Exception {
        mockMvc.perform(patch("/v1/amenities/00000000-0000-0000-0000-000000000001")
                        .with(user("plain").roles("USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void amenityCreateReachesValidationForAdmin() throws Exception {
        mockMvc.perform(post("/v1/amenities")
                        .with(user("boss").roles("ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }
}
