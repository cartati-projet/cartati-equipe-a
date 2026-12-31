package com.bankati.acquirer.web;

import java.util.UUID;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.acquirer.dto.AmountRequest;
import com.bankati.acquirer.dto.PaymentView;
import com.bankati.acquirer.dto.RefundView;
import com.bankati.acquirer.service.PaymentService;

import jakarta.validation.Valid;

/**
 * Appels de merchant-service. Jamais routés par la passerelle, protégés par X-Internal-Token. X-Merchant-Id désigne le
 * commerçant connecté (déjà authentifié par merchant-service) : un paiement d'un autre commerçant reste introuvable.
 */
@RestController
@RequestMapping("/internal/payments")
public class InternalPaymentController {

    private final PaymentService service;

    public InternalPaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping("/{id}/cancel")
    public PaymentView cancel(@RequestHeader("X-Merchant-Id") UUID merchantId, @PathVariable UUID id) {
        return service.cancel(merchantId, id, "MERCHANT_REQUEST");
    }

    /** Remboursement total ou partiel. L'en-tête Idempotency-Key (UUID, optionnel) identifie le remboursement. */
    @PostMapping("/{id}/refunds")
    public RefundView refund(@RequestHeader("X-Merchant-Id") UUID merchantId,
                             @RequestHeader(value = "Idempotency-Key", required = false) UUID refundId,
                             @PathVariable UUID id, @Valid @RequestBody AmountRequest body) {
        return service.refund(merchantId, id, refundId, body.amountCents());
    }

    @PostMapping("/{id}/capture")
    public PaymentView capture(@RequestHeader("X-Merchant-Id") UUID merchantId, @PathVariable UUID id) {
        return service.capture(merchantId, id);
    }
}
