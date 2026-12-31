package com.bankati.merchant.exception;

import org.springframework.http.HttpStatus;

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

    /** 404 aussi quand la transaction appartient à un autre commerçant. */
    public static ApiException transactionNotFound() {
        return new ApiException("TRANSACTION_NOT_FOUND", HttpStatus.NOT_FOUND, "Transaction introuvable");
    }

    public static ApiException acquirerUnavailable() {
        return new ApiException("SERVICE_UNAVAILABLE", HttpStatus.SERVICE_UNAVAILABLE,
                "L'acquéreur ne répond pas. Réessayez : la même demande ne s'exécute qu'une fois.");
    }
}
