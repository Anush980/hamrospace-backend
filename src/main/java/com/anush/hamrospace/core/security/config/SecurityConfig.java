package com.anush.hamrospace.core.security.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.RegexRequestMatcher;
import org.springframework.web.cors.CorsConfigurationSource;

import com.anush.hamrospace.common.constants.ApiPath;
import com.anush.hamrospace.core.security.constants.PublicPaths;
import com.anush.hamrospace.core.security.filter.JwtAuthFilter;
import com.anush.hamrospace.core.security.jwt.JwtAuthenticationEntryPoint;

import lombok.RequiredArgsConstructor;

@Configuration
@EnableMethodSecurity
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource corsConfigSource) throws Exception {
        http.cors(cors -> cors.configurationSource(corsConfigSource))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(eh -> eh.authenticationEntryPoint(jwtAuthenticationEntryPoint))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(PublicPaths.PUBLIC_PATHS).permitAll()
                        // Public listing browse/detail, recommendation feed and amenities. A UUID regex
                        // is used so that GET /v1/listings/me stays authenticated. The optional query
                        // suffix keeps paginated/detail requests public.
                        .requestMatchers(HttpMethod.GET, "/v1/listings", "/v1/listings/",
                                "/v1/recommendations/home", "/v1/recommendations/home/",
                                "/v1/amenities", "/v1/amenities/").permitAll()
                        .requestMatchers(new RegexRequestMatcher(
                                "^(?:/api)?/v1/listings/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}(?:\\?.*)?$",
                                "GET")).permitAll()
                        // Allow anonymous device token registration for promo/push (guest devices).
                        .requestMatchers(HttpMethod.POST,
                                "/v1/notifications/devices", "/v1/notifications/devices/",
                                "/api/v1/notifications/devices", "/api/v1/notifications/devices/").permitAll()
                        .requestMatchers(HttpMethod.DELETE,
                                "/v1/notifications/devices", "/v1/notifications/devices/",
                                "/api/v1/notifications/devices", "/api/v1/notifications/devices/").permitAll()
                        // Public promotional/announcement feed (no auth).
                        .requestMatchers(HttpMethod.GET,
                                "/v1/notifications/public", "/v1/notifications/public/",
                                "/api/v1/notifications/public", "/api/v1/notifications/public/").permitAll()
                        // Public home services (categories + providers) - no auth.
                        .requestMatchers(HttpMethod.GET,
                                "/v1/home-services", "/v1/home-services/",
                                "/v1/home-services/categories", "/v1/home-services/categories/",
                                "/api/v1/home-services", "/api/v1/home-services/",
                                "/api/v1/home-services/categories", "/api/v1/home-services/categories/").permitAll()
                        .requestMatchers(new RegexRequestMatcher(
                                "^(?:/api)?/v1/home-services/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}(?:\\?.*)?$",
                                "GET")).permitAll()
                        .requestMatchers(ApiPath.VERSION + ApiPath.ADMIN + "/**").hasRole("ADMIN")
                        .requestMatchers(ApiPath.VERSION + "/uploads/**").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
