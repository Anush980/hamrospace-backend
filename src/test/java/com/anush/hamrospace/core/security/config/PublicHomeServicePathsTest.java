package com.anush.hamrospace.core.security.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import com.anush.hamrospace.homeservice.controller.HomeServiceController;

class PublicHomeServicePathsTest {

    @Test
    void homeServiceTemplatesArePublicForAnonymousVisitors() {
        List<String> paths = Arrays.asList(SecurityConfig.PUBLIC_HOME_SERVICE_GET_PATHS);
        assertThat(paths).contains(
                "/v1/home-services/templates",
                "/api/v1/home-services/templates");
    }

    @Test
    void homeServiceTemplateHandlerIsNotAdminPreAuthorized() throws NoSuchMethodException {
        Method templates = Arrays.stream(HomeServiceController.class.getDeclaredMethods())
                .filter(m -> m.getName().equals("templates"))
                .findFirst()
                .orElseThrow();
        assertThat(templates.getAnnotation(PreAuthorize.class)).isNull();
    }
}
