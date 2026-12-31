package com.bankati.acquirer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.acquirer.domain.Payment;

/** Événement payment.status-changed. « revision » augmente à chaque changement : le consommateur ignore les anciens. */
public record PaymentEvent(UUID transactionId, UUID merchantId, String status, String declineCode, long amountCents,
                           long refundedCents, String currency, String channel, String cardMasked, long revision,
                           Instant createdAt, Instant updatedAt) {

    public static PaymentEvent from(Payment p) {
        return new PaymentEvent(p.getId(), p.getMerchantId(), p.getStatus().name(), p.getDeclineCode(),
                p.getAmountCents(), p.getRefundedCents(), p.getCurrency(), p.getChannel().name(), p.getCardMasked(),
                p.getRevision(), p.getCreatedAt(), p.getUpdatedAt());
    }
}
