package com.bankati.acquirer.client;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Réponse du switch (même forme que celle de l'émetteur). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SwitchResult(UUID transactionId, String status, String declineCode, boolean otpRequired,
                           String authorizationCode, Instant processedAt) {
}
