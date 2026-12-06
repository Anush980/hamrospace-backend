package com.anush.hamrospace.homeservice.dto.request;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record HomeServiceRequest(
                @NotNull UUID categoryId,
                @NotBlank @Size(max = 120) String name,
                @Size(max = 500) String photoUrl,
                @Size(max = 1000) String description,
                @Size(max = 1000) String servicesOffered,
                @DecimalMin(value = "0.0", inclusive = true) BigDecimal serviceCharge,
                @NotBlank @Size(max = 30) String phoneNumber,
                @Size(max = 30) String whatsappNumber,
                @Size(max = 255) String address,
                @Size(max = 100) String city,
                Double latitude,
                Double longitude,
                Boolean active) {
}
