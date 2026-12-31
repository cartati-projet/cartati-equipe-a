package com.bankati.acquirer.exception;

import org.springframework.http.HttpStatus;

/** Fabrique des erreurs de l'API, avec leurs codes stables. */
public final class Errors {

    private Errors() {
    }

    public static ApiException unauthenticated() {
        return new ApiException("UNAUTHENTICATED", HttpStatus.UNAUTHORIZED, "Authentification requise");
    }

    public static ApiException unauthorizedInternal() {
        return new ApiException("UNAUTHORIZED_INTERNAL", HttpStatus.UNAUTHORIZED, "Jeton interne absent ou invalide");
    }

    public static ApiException forbidden() {
        return new ApiException("FORBIDDEN", HttpStatus.FORBIDDEN, "Action non autorisée pour ce profil");
    }

    public static ApiException validation(String message) {
        return new ApiException("VALIDATION_ERROR", HttpStatus.BAD_REQUEST, message);
    }

    /** 404 aussi quand le paiement appartient à un autre commerçant : on ne révèle pas son existence. */
    public static ApiException paymentNotFound() {
        return new ApiException("PAYMENT_NOT_FOUND", HttpStatus.NOT_FOUND, "Paiement introuvable");
    }

    public static ApiException invalidTransition(String message) {
        return new ApiException("INVALID_STATE_TRANSITION", HttpStatus.CONFLICT, message);
    }

    public static ApiException idempotencyConflict() {
        return new ApiException("IDEMPOTENCY_CONFLICT", HttpStatus.CONFLICT,
                "Cette clé d'idempotence a déjà servi pour une demande différente");
    }

    public static ApiException refundExceedsCaptured() {
        return new ApiException("REFUND_EXCEEDS_CAPTURED", HttpStatus.CONFLICT,
                "Le cumul des remboursements dépasserait le montant capturé");
    }

    /** Le switch ne répond pas : la demande peut être renvoyée à l'identique, le paiement reste en attente. */
    public static ApiException switchUnavailable() {
        return new ApiException("SERVICE_UNAVAILABLE", HttpStatus.SERVICE_UNAVAILABLE,
                "Le réseau de paiement ne répond pas. Le paiement reste en attente : réessayez la même demande.");
    }
}
