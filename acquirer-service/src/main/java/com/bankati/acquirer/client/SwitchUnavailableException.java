package com.bankati.acquirer.client;

/** Pas de réponse exploitable du switch (délai dépassé, 5xx, 503). Le paiement reste EN_ATTENTE : jamais accepté par défaut. */
public class SwitchUnavailableException extends RuntimeException {

    public SwitchUnavailableException(String message) {
        super(message);
    }
}
