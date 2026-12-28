package com.anush.hamrospace.listing.dto.response;

public record ResolvedSpecificationResponse(
        String code,
        String name,
        String icon,
        Object value,
        String unit,
        boolean highlight) {
}
