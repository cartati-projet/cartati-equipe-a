package com.bankati.acquirer.service;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.bankati.acquirer.config.AcquirerProperties;
import com.bankati.acquirer.dto.CreatePaymentRequest;

/**
 * Empreinte d'une demande, pour reconnaître la même demande rejouée et refuser une clé d'idempotence réutilisée pour
 * autre chose. HMAC avec une clé secrète : un simple SHA-256 d'un numéro de carte se retrouve par force brute.
 * L'empreinte ne permet pas de retrouver le numéro, le CVV n'y entre pas.
 */
@Component
public class Fingerprint {

    private final byte[] key;

    public Fingerprint(AcquirerProperties properties) {
        String secret = properties.hmacKey();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("ACQUIRER_HMAC_KEY doit contenir au moins 32 caractères");
        }
        this.key = secret.getBytes(StandardCharsets.UTF_8);
    }

    public String of(java.util.UUID merchantId, CreatePaymentRequest r) {
        String what = r.walletToken() != null ? "TOKEN|" + r.walletToken()
                : r.card().number() + "|" + r.card().expiryMonth() + "|" + r.card().expiryYear();
        String text = merchantId + "|" + r.amountCents() + "|" + r.currency() + "|" + r.channel() + "|" + what;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(text.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("HMAC indisponible", e);
        }
    }
}
