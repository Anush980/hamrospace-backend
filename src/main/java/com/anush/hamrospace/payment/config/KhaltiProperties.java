package com.anush.hamrospace.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.payment.khalti")
public class KhaltiProperties {

    private boolean enabled = false;
    private String secretKey;
    private String initiateUrl;
    private String lookupUrl;
    private String returnUrl;
    private String websiteUrl;
    private String refundUrl;
}
