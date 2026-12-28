package com.anush.hamrospace.homeservice.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record HomeServiceSummaryResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        String name,
        String photoUrl,
        String servicesOffered,
        BigDecimal serviceCharge,
        String phoneNumber,
        String whatsappNumber,
        String address,
        String city,
        Double distanceKm,
        UUID ownerId
) {
    
}
