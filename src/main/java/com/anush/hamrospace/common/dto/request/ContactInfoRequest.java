package com.anush.hamrospace.common.dto.request;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ContactInfoRequest(
        @Size(max = 120, message = "Contact name must not exceed 120 characters")
        String name,

        @Size(max = 30, message = "Phone number must not exceed 30 characters")
        @Pattern(regexp = "^$|^[+0-9\\s-]{7,30}$", message = "Invalid phone number format")
        String phoneNumber,

        @Size(max = 30, message = "WhatsApp number must not exceed 30 characters")
        @Pattern(regexp = "^$|^[+0-9\\s-]{7,30}$", message = "Invalid WhatsApp number format")
        String whatsappNumber) {
}