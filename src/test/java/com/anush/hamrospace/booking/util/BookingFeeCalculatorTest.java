package com.anush.hamrospace.booking.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.anush.hamrospace.core.config.booking.BookingProperties;
import com.anush.hamrospace.listing.enums.PricingType;

class BookingFeeCalculatorTest {

    private BookingFeeCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new BookingFeeCalculator(new BookingProperties());
    }

    @Test
    void monthlyFeeIsTenPercentWithTwentyPercentPlatformShare() {
        BookingFeeBreakdown result = calculator.calculate(PricingType.PER_MONTH, new BigDecimal("10000"), 1);

        assertThat(result.totalPrice()).isEqualByComparingTo("10000");
        assertThat(result.bookingFeeAmount()).isEqualByComparingTo("1000");
        assertThat(result.platformFeeAmount()).isEqualByComparingTo("200");
        assertThat(result.ownerCreditAmount()).isEqualByComparingTo("800");
        assertThat(result.amountDueAtCheckIn()).isEqualByComparingTo("9200");
    }

    @Test
    void monthlyFeeHasNoMinimumOrMaximum() {
        BookingFeeBreakdown result = calculator.calculate(PricingType.PER_MONTH, new BigDecimal("1000"), 1);

        assertThat(result.bookingFeeAmount()).isEqualByComparingTo("100");
        assertThat(result.amountDueAtCheckIn()).isEqualByComparingTo("920");
    }

    @Test
    void nightlyFeeUsesFirstNightPriceAndMinimum() {
        BookingFeeBreakdown result = calculator.calculate(PricingType.PER_NIGHT, new BigDecimal("500"), 3);

        assertThat(result.totalPrice()).isEqualByComparingTo("1500");
        assertThat(result.bookingFeeAmount()).isEqualByComparingTo("200");
        assertThat(result.platformFeeAmount()).isEqualByComparingTo("40");
        assertThat(result.ownerCreditAmount()).isEqualByComparingTo("160");
        assertThat(result.amountDueAtCheckIn()).isEqualByComparingTo("1340");
    }

    @Test
    void nightlyFeeIsCappedAtOneThousand() {
        BookingFeeBreakdown result = calculator.calculate(PricingType.PER_NIGHT, new BigDecimal("6000"), 1);

        assertThat(result.bookingFeeAmount()).isEqualByComparingTo("1000");
        assertThat(result.platformFeeAmount()).isEqualByComparingTo("200");
        assertThat(result.ownerCreditAmount()).isEqualByComparingTo("800");
        assertThat(result.amountDueAtCheckIn()).isEqualByComparingTo("5200");
    }
}
