package com.bankati.merchant.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "merchant")
public record MerchantProperties(String internalToken, String acquirerServiceUrl, Acquirer acquirer) {

    public record Acquirer(Duration connectTimeout, Duration readTimeout) {
    }
}
