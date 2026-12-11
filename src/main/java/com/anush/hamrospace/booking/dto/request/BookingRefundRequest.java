package com.anush.hamrospace.booking.dto.request;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;

public record BookingRefundRequest(
        @DecimalMin(value = "0.0", inclusive = true, message = "Additional deduction cannot be negative")
        BigDecimal additionalDeduction
) {}
