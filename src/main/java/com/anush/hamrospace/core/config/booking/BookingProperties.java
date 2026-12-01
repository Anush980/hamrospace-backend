package com.anush.hamrospace.core.config.booking;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.booking")
public class BookingProperties {

    /**
     * Kept for backward compatibility with older configs. New code uses
     * monthlyFeePercentage / nightlyFeePercentage.
     */
    private BigDecimal feePercentage = BigDecimal.TEN;

    private BigDecimal monthlyFeePercentage = BigDecimal.TEN;

    private BigDecimal nightlyFeePercentage = new BigDecimal("20");

    private BigDecimal nightlyMinFee = new BigDecimal("200");

    private BigDecimal nightlyMaxFee = new BigDecimal("1000");

    private BigDecimal platformFeeShare = new BigDecimal("20");

    private BigDecimal monthlyMinRent = new BigDecimal("1000");

    private long paymentWindowHours = 24;
}
