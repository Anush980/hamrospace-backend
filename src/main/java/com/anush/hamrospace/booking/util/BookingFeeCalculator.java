package com.anush.hamrospace.booking.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.stereotype.Component;

import com.anush.hamrospace.core.config.booking.BookingProperties;
import com.anush.hamrospace.listing.enums.PricingType;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class BookingFeeCalculator {

    private static final int SCALE = 2;

    private final BookingProperties properties;

    public BookingFeeBreakdown calculate(PricingType pricingType, BigDecimal price, int numberOfNights) {
        return calculate(pricingType, price, numberOfNights, BigDecimal.ZERO);
    }

    public BookingFeeBreakdown calculate(
            PricingType pricingType,
            BigDecimal price,
            int numberOfNights,
            BigDecimal securityDeposit) {
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Price must be greater than zero");
        }

        BigDecimal deposit = (securityDeposit != null && securityDeposit.compareTo(BigDecimal.ZERO) > 0)
                ? securityDeposit.setScale(SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal platformFee = (properties.getPlatformFee() != null
                && properties.getPlatformFee().compareTo(BigDecimal.ZERO) > 0)
                ? properties.getPlatformFee().setScale(SCALE, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(SCALE, RoundingMode.HALF_UP);

        BigDecimal upfrontTotal = deposit.add(platformFee).setScale(SCALE, RoundingMode.HALF_UP);

        int nights = (pricingType == PricingType.PER_NIGHT || pricingType == PricingType.PER_DAY)
                ? Math.max(1, numberOfNights)
                : 1;
        BigDecimal totalPrice = price.multiply(BigDecimal.valueOf(nights))
                .setScale(SCALE, RoundingMode.HALF_UP);

        return new BookingFeeBreakdown(totalPrice, upfrontTotal, platformFee, deposit, totalPrice);
    }
}
