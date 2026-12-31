package com.bankati.merchant.web;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.merchant.client.AcquirerClient;
import com.bankati.merchant.dto.DailyStatement;
import com.bankati.merchant.dto.PageView;
import com.bankati.merchant.dto.RefundRequest;
import com.bankati.merchant.dto.TransactionView;
import com.bankati.merchant.exception.Errors;
import com.bankati.merchant.security.Access;
import com.bankati.merchant.service.MerchantQueryService;
import com.fasterxml.jackson.databind.JsonNode;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;

/** Espace commerçant. Le commerçant ne voit et ne commande que ses propres transactions. */
@RestController
@RequestMapping("/api/merchant")
@SecurityRequirement(name = "bearerAuth")
public class MerchantController {

    private final MerchantQueryService queries;
    private final AcquirerClient acquirer;
    private final Access access;

    public MerchantController(MerchantQueryService queries, AcquirerClient acquirer, Access access) {
        this.queries = queries;
        this.acquirer = acquirer;
        this.access = access;
    }

    @GetMapping("/transactions")
    public PageView<TransactionView> list(@RequestHeader(value = "Authorization", required = false) String authorization,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                          @RequestParam(required = false) String status,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return queries.list(access.merchant(authorization).userId(), from, to, status, page, size);
    }

    @GetMapping("/transactions/{id}")
    public TransactionView get(@RequestHeader(value = "Authorization", required = false) String authorization,
                               @PathVariable UUID id) {
        return queries.get(access.merchant(authorization).userId(), id);
    }

    /** Annulation d'un paiement autorisé, non capturé. Délègue à l'acquéreur. */
    @PostMapping("/transactions/{id}/cancel")
    public JsonNode cancel(@RequestHeader(value = "Authorization", required = false) String authorization,
                           @PathVariable UUID id) {
        UUID merchant = access.merchant(authorization).userId();
        queries.get(merchant, id); // vérifie que la transaction est bien la sienne
        return acquirer.cancel(merchant, id);
    }

    @PostMapping("/transactions/{id}/capture")
    public JsonNode capture(@RequestHeader(value = "Authorization", required = false) String authorization,
                            @PathVariable UUID id) {
        UUID merchant = access.merchant(authorization).userId();
        queries.get(merchant, id);
        return acquirer.capture(merchant, id);
    }

    /**
     * Remboursement total ou partiel. L'en-tête Idempotency-Key (UUID) identifie le remboursement : si la réponse se
     * perd, le commerçant renvoie la même demande avec la même clé et ne rembourse qu'une fois.
     */
    @PostMapping("/transactions/{id}/refund")
    public JsonNode refund(@RequestHeader(value = "Authorization", required = false) String authorization,
                           @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                           @PathVariable UUID id, @Valid @RequestBody RefundRequest body) {
        UUID merchant = access.merchant(authorization).userId();
        queries.get(merchant, id);
        return acquirer.refund(merchant, id, parseKey(idempotencyKey), body.amountCents());
    }

    @GetMapping("/statements/daily")
    public DailyStatement daily(@RequestHeader(value = "Authorization", required = false) String authorization,
                                @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return queries.daily(access.merchant(authorization).userId(), date);
    }

    private static UUID parseKey(String key) {
        if (key == null || key.isBlank()) {
            return UUID.randomUUID();
        }
        try {
            return UUID.fromString(key.trim());
        } catch (IllegalArgumentException e) {
            throw Errors.validation("Idempotency-Key doit être un UUID");
        }
    }
}
