package com.anush.hamrospace.booking.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record CounterOfferRequest(
        @NotNull(message = "Counter price is required")
        @DecimalMin(value = "1.0", message = "Counter price must be greater than zero")
        BigDecimal counterPrice
) {}
