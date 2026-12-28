package com.anush.hamrospace.amenity.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AmenityRequest(
    @NotBlank(message = "Amenity name is required")
    @Size(max = 100, message = "Amenity name must be at most 100 characters")
    String name,
    @Size(max = 255, message = "Description must be at most 255 characters")
    String description,
    @Size(max = 100, message = "Icon URL must be at most 100 characters")
    String iconUrl,
    Boolean featured,
    Boolean active
)
{}
