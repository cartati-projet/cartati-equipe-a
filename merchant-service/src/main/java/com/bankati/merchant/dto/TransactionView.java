package com.bankati.merchant.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.merchant.domain.MerchantTransaction;

public record TransactionView(UUID transactionId, String status, String declineCode, long amountCents,
                              long refundedCents, String currency, String channel, String cardMasked,
                              Instant createdAt, Instant updatedAt) {

    public static TransactionView from(MerchantTransaction t) {
        return new TransactionView(t.getTransactionId(), t.getStatus(), t.getDeclineCode(), t.getAmountCents(),
                t.getRefundedCents(), t.getCurrency(), t.getChannel(), t.getCardMasked(), t.getCreatedAt(),
                t.getUpdatedAt());
    }
}
