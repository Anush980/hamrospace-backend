package com.anush.hamrospace.homeservice.dto.response;

import java.util.UUID;

public record ServiceCategoryResponse(
        UUID id,
        String name,
        String iconKey,
        String description,
        boolean active
) {}
