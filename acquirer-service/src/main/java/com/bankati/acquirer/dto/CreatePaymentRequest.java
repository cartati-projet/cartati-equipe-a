package com.bankati.acquirer.dto;

import com.bankati.acquirer.domain.Channel;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Montant en centimes entiers. autoCapture (défaut : true) capture tout de suite après l'autorisation ;
 * avec false, le commerçant capture ou annule plus tard.
 */
public record CreatePaymentRequest(@NotNull @Min(1) Long amountCents,
                                   @NotNull @Pattern(regexp = "^[A-Z]{3}$") String currency,
                                   @NotNull Channel channel,
                                   @Valid CardInput card,
                                   @Pattern(regexp = "^wt_[A-Za-z0-9_-]{20,90}$") String walletToken,
                                   Boolean autoCapture) {

    /** Ce qui est affiché à la place du numéro quand le paiement vient d'un jeton de portefeuille. */
    public static final String WALLET_MASK = "WALLET";

    /** Une carte, ou un jeton de portefeuille (canal WALLET seulement), jamais les deux ni aucun. */
    @JsonIgnore
    @AssertTrue(message = "Fournir soit card, soit walletToken (canal WALLET uniquement)")
    public boolean isCardOrToken() {
        if (walletToken != null) {
            return card == null && channel == Channel.WALLET;
        }
        return card != null;
    }

    /** Numéro masqué à afficher et à enregistrer. */
    public String cardMasked() {
        return card != null ? card.masked() : WALLET_MASK;
    }

    @Override
    public String toString() {
        return "CreatePaymentRequest[amountCents=" + amountCents + ", channel=" + channel + "]";
    }

    /** Le CVV est obligatoire, sauf pour un paiement par portefeuille mobile. */
    @JsonIgnore
    @AssertTrue(message = "Le CVV est obligatoire sauf pour un paiement WALLET")
    public boolean isCvvProvidedWhenRequired() {
        return card == null || channel == null || channel == Channel.WALLET || card.cvv() != null;
    }

    public boolean capturesAutomatically() {
        return autoCapture == null || autoCapture;
    }
}
