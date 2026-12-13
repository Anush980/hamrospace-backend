package com.anush.hamrospace.homeservice.dto.response;

import java.util.UUID;

public record ServiceOfferingTemplateResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        String name,
        boolean active
) {}
