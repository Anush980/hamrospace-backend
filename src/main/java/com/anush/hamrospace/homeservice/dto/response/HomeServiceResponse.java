package com.anush.hamrospace.homeservice.dto.response;

import java.math.BigDecimal;
import java.util.UUID;

public record HomeServiceResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        String categoryIconKey,
        String name,
        String photoUrl,
        String description,
        String servicesOffered,
        BigDecimal serviceCharge,
        String phoneNumber,
        String whatsappNumber,
        String address,
        String city,
        Double latitude,
        Double longitude,
        Double distanceKm,
        boolean active,
        String approvalStatus,
        String rejectionReason,
        java.util.UUID ownerId
) {}
