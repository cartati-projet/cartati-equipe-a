package com.bankati.acquirer.client;

import java.time.Instant;
import java.util.UUID;

import com.bankati.acquirer.domain.Channel;
import com.bankati.acquirer.dto.CardInput;

/** Les appels de l'acquéreur vers le switch. Une interface pour pouvoir la remplacer par un faux dans les tests. */
public interface SwitchClient {

    record Authorization(UUID transactionId, UUID merchantId, String merchantCountry, long amountCents,
                         String currency, Channel channel, CardInput card, String walletToken,
                         Instant requestedAt) {
        @Override
        public String toString() {
            return "Authorization[transactionId=" + transactionId + ", amountCents=" + amountCents + "]";
        }
    }

    SwitchResult authorize(Authorization authorization);

    SwitchResult otp(UUID transactionId, String otp);

    SwitchResult status(UUID transactionId);

    SwitchResult capture(UUID transactionId, long amountCents);

    SwitchResult cancel(UUID transactionId, String reason);

    SwitchRefundResult refund(UUID refundId, UUID transactionId, long amountCents);
}
