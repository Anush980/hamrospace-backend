package com.anush.hamrospace.listing.dto.response;

import java.util.List;
import java.util.UUID;

import com.anush.hamrospace.listing.enums.SpecInputType;

public record SpecificationResponse(
        UUID id,
        String code,
        String name,
        String icon,
        SpecInputType inputType,
        String unit,
        List<String> options,
        boolean active) {
}
