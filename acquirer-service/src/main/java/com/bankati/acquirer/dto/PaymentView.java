package com.bankati.acquirer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.acquirer.domain.Channel;
import com.bankati.acquirer.domain.Payment;
import com.bankati.acquirer.domain.PaymentStatus;

/** Ce que voit le client de l'API. Le numéro de carte est toujours masqué. */
public record PaymentView(UUID transactionId, PaymentStatus status, String declineCode, boolean otpRequired,
                          long amountCents, String currency, Channel channel, String cardMasked,
                          long refundedCents, Instant createdAt, Instant updatedAt) {

    public static PaymentView from(Payment p) {
        return new PaymentView(p.getId(), p.getStatus(), p.getDeclineCode(), p.isOtpRequired(), p.getAmountCents(),
                p.getCurrency(), p.getChannel(), p.getCardMasked(), p.getRefundedCents(), p.getCreatedAt(),
                p.getUpdatedAt());
    }
}
