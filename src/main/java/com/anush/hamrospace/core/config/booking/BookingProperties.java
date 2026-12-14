package com.anush.hamrospace.core.config.booking;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.booking")
public class BookingProperties {

    private BigDecimal platformFee = BigDecimal.ZERO;

    private BigDecimal monthlyMinRent = new BigDecimal("1000");

    private long paymentWindowHours = 24;

    private long lateCancelHours = 12;

    private int lateCancelGuestRefundPercent = 80;

    private int noShowGuestRefundPercent = 50;
}
