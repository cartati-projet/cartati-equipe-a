package com.bankati.acquirer.web;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.acquirer.dto.CreatePaymentRequest;
import com.bankati.acquirer.dto.OtpRequest;
import com.bankati.acquirer.dto.PaymentView;
import com.bankati.acquirer.exception.Errors;
import com.bankati.acquirer.security.Access;
import com.bankati.acquirer.service.PaymentService;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

/** Point d'entrée des paiements pour la boutique et le terminal (rôle MERCHANT). */
@RestController
@RequestMapping("/api/acquirer/payments")
@SecurityRequirement(name = "bearerAuth")
public class PaymentController {

    private final PaymentService service;
    private final Access access;

    public PaymentController(PaymentService service, Access access) {
        this.service = service;
        this.access = access;
    }

    /**
     * Crée un paiement. L'en-tête Idempotency-Key (un UUID, optionnel) devient l'identifiant de transaction : rejouer la
     * même demande avec la même clé renvoie le même paiement, sans second débit. Un paiement sans réponse du réseau
     * reste EN_ATTENTE (statut dans la réponse), jamais accepté par défaut.
     */
    @PostMapping
    public PaymentView create(@RequestHeader(value = "Authorization", required = false) String authorization,
                              @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                              @Valid @RequestBody CreatePaymentRequest request) {
        UUID merchant = access.merchant(authorization).userId();
        return service.create(merchant, parseKey(idempotencyKey), request);
    }

    @PostMapping("/{id}/otp")
    public PaymentView otp(@RequestHeader(value = "Authorization", required = false) String authorization,
                           @PathVariable UUID id, @Valid @RequestBody OtpRequest request) {
        return service.submitOtp(access.merchant(authorization).userId(), id, request.otp());
    }

    @GetMapping("/{id}")
    public PaymentView get(@RequestHeader(value = "Authorization", required = false) String authorization,
                           @PathVariable UUID id) {
        return service.get(access.merchant(authorization).userId(), id);
    }

    @PostMapping("/{id}/capture")
    public PaymentView capture(@RequestHeader(value = "Authorization", required = false) String authorization,
                               @PathVariable UUID id) {
        return service.capture(access.merchant(authorization).userId(), id);
    }

    private static UUID parseKey(String key) {
        if (key == null || key.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(key.trim());
        } catch (IllegalArgumentException e) {
            throw Errors.validation("Idempotency-Key doit être un UUID");
        }
    }
}
