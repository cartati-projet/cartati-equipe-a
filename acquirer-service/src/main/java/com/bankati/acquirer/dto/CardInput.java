package com.bankati.acquirer.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Données de carte saisies sur la page de paiement ou le terminal. Elles ne sont jamais stockées ni journalisées.
 * Le CVV est facultatif uniquement pour un paiement WALLET (le portefeuille ne le conserve pas) : voir CreatePaymentRequest.
 */
public record CardInput(@NotNull @Pattern(regexp = "^[0-9]{16}$", message = "16 chiffres attendus") String number,
                        @NotNull @Min(1) @Max(12) Integer expiryMonth,
                        @NotNull @Min(2000) @Max(2099) Integer expiryYear,
                        @Pattern(regexp = "^[0-9]{3}$", message = "3 chiffres attendus") String cvv) {

    @Override
    public String toString() {
        return "CardInput[***]";
    }

    public String masked() {
        return number.substring(0, 6) + "******" + number.substring(12);
    }
}
