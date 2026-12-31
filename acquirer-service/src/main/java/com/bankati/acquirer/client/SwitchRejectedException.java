package com.bankati.acquirer.client;

/** Le switch a répondu clairement par un refus de la demande (4xx) : ce n'est pas une panne. */
public class SwitchRejectedException extends RuntimeException {

    private final String code;

    public SwitchRejectedException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
