package com.bankati.acquirer.client;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** state : PENDING, DONE ou FAILED. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SwitchRefundResult(UUID refundId, UUID transactionId, long amountCents, String state) {
}
