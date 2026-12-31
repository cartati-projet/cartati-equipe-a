package com.bankati.merchant.client;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;

/** Les ordres que le commerçant donne à l'acquéreur. */
public interface AcquirerClient {

    JsonNode cancel(UUID merchantId, UUID transactionId);

    JsonNode capture(UUID merchantId, UUID transactionId);

    JsonNode refund(UUID merchantId, UUID transactionId, UUID refundId, long amountCents);
}
