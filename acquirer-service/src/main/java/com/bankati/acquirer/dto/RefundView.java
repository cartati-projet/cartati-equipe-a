package com.bankati.acquirer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.acquirer.domain.Refund;
import com.bankati.acquirer.domain.RefundStatus;

public record RefundView(UUID refundId, UUID transactionId, long amountCents, RefundStatus status, Instant createdAt) {

    public static RefundView from(Refund r) {
        return new RefundView(r.getId(), r.getPaymentId(), r.getAmountCents(), r.getStatus(), r.getCreatedAt());
    }
}
