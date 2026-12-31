package com.bankati.acquirer.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "acquirer")
public record AcquirerProperties(String internalToken, String switchServiceUrl, String merchantCountry, String hmacKey,
                         Switch sw, Jobs jobs, Publisher publisher) {

    /** Délais vers le switch. Contrat : acquéreur -> switch 8 s, plus long que switch -> émetteur (3 s). */
    public record Switch(Duration connectTimeout, Duration readTimeout) {
    }

    /** Reprises : paiements sans réponse, captures et remboursements à rejouer. */
    public record Jobs(boolean enabled, long intervalMs, Duration pendingAfter, int maxAttempts) {
    }

    public record Publisher(boolean enabled, long intervalMs) {
    }
}
