package com.anush.hamrospace.core.security.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.crypto.password.PasswordEncoder;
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

    /** Public GET endpoints for home services, including anonymous template listing. */
    static final String[] PUBLIC_HOME_SERVICE_GET_PATHS = {
            "/v1/home-services", "/v1/home-services/",
            "/v1/home-services/categories", "/v1/home-services/categories/",
            "/v1/home-services/templates", "/v1/home-services/templates/",
            "/api/v1/home-services", "/api/v1/home-services/",
            "/api/v1/home-services/categories", "/api/v1/home-services/categories/",
            "/api/v1/home-services/templates", "/api/v1/home-services/templates/"
    };

    private final JwtAuthFilter jwtAuthFilter;
    private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;

    @Bean
    @Order(1)
    public SecurityFilterChain managementFilterChain(HttpSecurity http,
            @Value("${app.monitoring.username:prometheus}") String username,
            @Value("${app.monitoring.password:}") String password,
            PasswordEncoder passwordEncoder) throws Exception {
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        if (password == null || password.isBlank()) {
            // Metrics endpoint is disabled until MONITORING_PASSWORD is configured.
            return http.securityMatcher("/actuator/**")
                    .authorizeHttpRequests(auth -> auth.anyRequest().denyAll())
                    .httpBasic(basic -> basic.realmName("HamroSpace Management"))
                    .build();
        }
        UserDetails monitoringUser = User.withUsername(username)
                .password(passwordEncoder.encode(password))
                .roles("MONITORING")
                .build();
        return http.securityMatcher("/actuator/**")
                .userDetailsService(new InMemoryUserDetailsManager(monitoringUser))
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .httpBasic(basic -> basic.realmName("HamroSpace Management"))
                .build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http,
            @Qualifier("corsConfigurationSource") CorsConfigurationSource corsConfigSource) throws Exception {
        http.cors(cors -> cors.configurationSource(corsConfigSource))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(eh -> eh.authenticationEntryPoint(jwtAuthenticationEntryPoint))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(PublicPaths.PUBLIC_PATHS).permitAll()
                        // Owner listing list stays authenticated.
                        .requestMatchers(HttpMethod.GET, "/v1/listings/me", "/v1/listings/me/",
                                "/api/v1/listings/me", "/api/v1/listings/me/").authenticated()
                        // Public listing browse/detail, recommendation feed and amenities.
                        // No UUID regex: malformed ids reach MVC and return 400 instead of 401.
                        .requestMatchers(HttpMethod.GET, "/v1/listings", "/v1/listings/",
                                "/v1/listings/*", "/api/v1/listings/*",
                                "/v1/recommendations/home", "/v1/recommendations/home/",
                                "/v1/amenities", "/v1/amenities/").permitAll()
                        // Public listing Q&A: anyone (including guests) can read questions and host replies.
                        .requestMatchers(HttpMethod.GET,
                                ApiPath.VERSION + ApiPath.LISTING + "/*" + ApiPath.QUESTION,
                                ApiPath.VERSION + ApiPath.LISTING + "/*" + ApiPath.QUESTION + "/",
                                "/api" + ApiPath.VERSION + ApiPath.LISTING + "/*" + ApiPath.QUESTION,
                                "/api" + ApiPath.VERSION + ApiPath.LISTING + "/*" + ApiPath.QUESTION + "/")
                        .permitAll()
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
                        // Public home services (categories, templates + providers) - no auth.
                        .requestMatchers(HttpMethod.GET, PUBLIC_HOME_SERVICE_GET_PATHS).permitAll()
                        .requestMatchers(new RegexRequestMatcher(
                                "^(?:/api)?/v1/home-services/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}(?:\\?.*)?$",
                                "GET")).permitAll()
                        // Amenity writes are admin-only at the filter chain level so non-admins
                        // get 403 even when the request body would fail validation.
                        .requestMatchers(HttpMethod.POST,
                                ApiPath.VERSION + ApiPath.AMENITY, ApiPath.VERSION + ApiPath.AMENITY + "/",
                                "/api" + ApiPath.VERSION + ApiPath.AMENITY, "/api" + ApiPath.VERSION + ApiPath.AMENITY + "/")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH,
                                ApiPath.VERSION + ApiPath.AMENITY + "/**",
                                "/api" + ApiPath.VERSION + ApiPath.AMENITY + "/**")
                        .hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE,
                                ApiPath.VERSION + ApiPath.AMENITY + "/**",
                                "/api" + ApiPath.VERSION + ApiPath.AMENITY + "/**")
                        .hasRole("ADMIN")
                        .requestMatchers(ApiPath.VERSION + ApiPath.ADMIN + "/**").hasRole("ADMIN")
                        .requestMatchers(ApiPath.VERSION + "/uploads/**").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
