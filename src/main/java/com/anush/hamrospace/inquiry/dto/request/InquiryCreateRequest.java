package com.anush.hamrospace.inquiry.dto.request;

import java.time.Instant;
import java.util.UUID;

import com.anush.hamrospace.core.config.jackson.LenientInstantDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record InquiryCreateRequest(
                @NotNull(message = "Listing id is required") UUID listingId,
                @Size(max = 2000, message = "Message must not exceed 2000 characters") String message,
                @JsonDeserialize(using = LenientInstantDeserializer.class) Instant visitRequestedAt) {
}
