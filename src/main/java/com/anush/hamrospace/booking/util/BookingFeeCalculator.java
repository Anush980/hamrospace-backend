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
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Price must be greater than zero");
        }

        BigDecimal fee = pricingType == PricingType.PER_NIGHT
                ? calculateNightlyFee(price)
                : calculateMonthlyFee(price);

        BigDecimal platformFee = multiply(fee, percentage(properties.getPlatformFeeShare()));
        BigDecimal ownerCredit = fee.subtract(platformFee).setScale(SCALE, RoundingMode.HALF_UP);

        int nights = pricingType == PricingType.PER_NIGHT ? Math.max(1, numberOfNights) : 1;
        BigDecimal totalPrice = price.multiply(BigDecimal.valueOf(nights))
                .setScale(SCALE, RoundingMode.HALF_UP);
        BigDecimal amountDueAtCheckIn = totalPrice.subtract(ownerCredit)
                .setScale(SCALE, RoundingMode.HALF_UP);

        return new BookingFeeBreakdown(totalPrice, fee, platformFee, ownerCredit, amountDueAtCheckIn);
    }

    private BigDecimal calculateMonthlyFee(BigDecimal rent) {
        BigDecimal rate = percentage(properties.getMonthlyFeePercentage() != null
                ? properties.getMonthlyFeePercentage()
                : properties.getFeePercentage());
        return multiply(rent, rate);
    }

    private BigDecimal calculateNightlyFee(BigDecimal nightPrice) {
        BigDecimal fee = multiply(nightPrice, percentage(properties.getNightlyFeePercentage()));
        BigDecimal min = properties.getNightlyMinFee();
        BigDecimal max = properties.getNightlyMaxFee();

        if (min != null && fee.compareTo(min) < 0) {
            return min.setScale(SCALE, RoundingMode.HALF_UP);
        }
        if (max != null && fee.compareTo(max) > 0) {
            return max.setScale(SCALE, RoundingMode.HALF_UP);
        }
        return fee;
    }

    private BigDecimal percentage(BigDecimal percentage) {
        if (percentage == null) {
            return BigDecimal.ZERO;
        }
        return percentage.divide(BigDecimal.valueOf(100), SCALE, RoundingMode.HALF_UP);
    }

    private BigDecimal multiply(BigDecimal value, BigDecimal rate) {
        return value.multiply(rate).setScale(SCALE, RoundingMode.HALF_UP);
    }
}
