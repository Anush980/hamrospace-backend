package com.anush.hamrospace.booking.util;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.anush.hamrospace.core.config.booking.BookingProperties;
import com.anush.hamrospace.listing.enums.PricingType;

class BookingFeeCalculatorTest {

    private BookingProperties props;
    private BookingFeeCalculator calculator;

    @BeforeEach
    void setUp() {
        props = new BookingProperties();
        calculator = new BookingFeeCalculator(props);
    }

    @Test
    void upfrontTotalIsSecurityDepositPlusZeroPlatformFeeByDefault() {
        BookingFeeBreakdown result = calculator.calculate(
                PricingType.PER_MONTH, new BigDecimal("10000"), 1, new BigDecimal("5000"));

        assertThat(result.totalPrice()).isEqualByComparingTo("10000");
        assertThat(result.bookingFeeAmount()).isEqualByComparingTo("5000");
        assertThat(result.platformFeeAmount()).isEqualByComparingTo("0");
        assertThat(result.ownerCreditAmount()).isEqualByComparingTo("5000");
        assertThat(result.amountDueAtCheckIn()).isEqualByComparingTo("10000");
    }

    @Test
    void noDepositAndZeroPlatformFeeMeansZeroUpfront() {
        BookingFeeBreakdown result = calculator.calculate(PricingType.PER_MONTH, new BigDecimal("1000"), 1);

        assertThat(result.bookingFeeAmount()).isEqualByComparingTo("0");
        assertThat(result.platformFeeAmount()).isEqualByComparingTo("0");
        assertThat(result.ownerCreditAmount()).isEqualByComparingTo("0");
        assertThat(result.amountDueAtCheckIn()).isEqualByComparingTo("1000");
    }

    @Test
    void nightlyMultipliesNightsForTotalPriceAndIncludesConfiguredPlatformFee() {
        props.setPlatformFee(new BigDecimal("100"));
        BookingFeeBreakdown result = calculator.calculate(
                PricingType.PER_NIGHT, new BigDecimal("500"), 3, new BigDecimal("300"));

        assertThat(result.totalPrice()).isEqualByComparingTo("1500");
        assertThat(result.bookingFeeAmount()).isEqualByComparingTo("400");
        assertThat(result.platformFeeAmount()).isEqualByComparingTo("100");
        assertThat(result.ownerCreditAmount()).isEqualByComparingTo("300");
        assertThat(result.amountDueAtCheckIn()).isEqualByComparingTo("1500");
    }
}
