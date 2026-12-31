package com.bankati.merchant.domain;

import java.time.Instant;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Événement payment.status-changed publié par acquirer-service (contrat partagé). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaymentEvent(UUID transactionId, UUID merchantId, String status, String declineCode, long amountCents,
                           long refundedCents, String currency, String channel, String cardMasked, long revision,
                           Instant createdAt, Instant updatedAt) {
}
