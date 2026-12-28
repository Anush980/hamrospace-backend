package com.anush.hamrospace.core.security.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

class CorsConfigTest {

    @Test
    void allowsConfiguredOriginWithoutTrailingSlashAndRejectsWildcard() {
        CorsConfigurationSource source = new CorsConfig(
                new CorsProperties(List.of("http://localhost:5173/", "https://admin.example.com")))
                .corsConfigurationSource();
        CorsConfiguration config = source.getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/v1/health"));
        assertThat(config).isNotNull();
        assertThat(config.getAllowedOrigins()).containsExactly("http://localhost:5173", "https://admin.example.com");
        assertThat(config.checkOrigin("http://localhost:5173")).isEqualTo("http://localhost:5173");
        assertThat(config.checkOrigin("https://evil.example")).isNull();

        assertThatThrownBy(() -> new CorsConfig(new CorsProperties(List.of("*"))).corsConfigurationSource())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("wildcard");
    }
}
