package com.bankati.acquirer.client;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bankati.acquirer.config.AcquirerProperties;
import com.bankati.acquirer.config.InternalTokenFilter;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Appelle switch-service. Délai du contrat : 8 s (plus long que switch -> émetteur, 3 s).
 * Un délai dépassé, un 5xx ou un 503 lèvent SwitchUnavailableException : l'appelant garde le paiement EN_ATTENTE
 * et peut renvoyer la MÊME demande (même identifiant), ce qui ne débite jamais deux fois.
 * On ne journalise jamais le corps d'une requête (numéro, CVV, OTP) ni celui d'une réponse.
 */
@Component
public class HttpSwitchClient implements SwitchClient {

    private static final Logger log = LoggerFactory.getLogger(HttpSwitchClient.class);

    private static final com.fasterxml.jackson.databind.ObjectMapper MAPPER = new com.fasterxml.jackson.databind.ObjectMapper();

    private final RestClient client;
    private final String token;

    public HttpSwitchClient(RestClient.Builder builder, AcquirerProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) properties.sw().connectTimeout().toMillis());
        factory.setReadTimeout((int) properties.sw().readTimeout().toMillis());
        this.client = builder.baseUrl(properties.switchServiceUrl()).requestFactory(factory).build();
        this.token = properties.internalToken();
    }

    @Override
    public SwitchResult authorize(Authorization a) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("transactionId", a.transactionId());
        body.put("merchantId", a.merchantId());
        body.put("merchantCountry", a.merchantCountry());
        body.put("amountCents", a.amountCents());
        body.put("currency", a.currency());
        body.put("channel", a.channel().name());
        if (a.walletToken() != null) {
            body.put("walletToken", a.walletToken()); // paiement par portefeuille : jeton à la place de la carte
        } else {
            Map<String, Object> card = new LinkedHashMap<>();
            card.put("number", a.card().number());
            card.put("expiryMonth", a.card().expiryMonth());
            card.put("expiryYear", a.card().expiryYear());
            if (a.card().cvv() != null) {
                card.put("cvv", a.card().cvv());
            }
            body.put("card", card);
        }
        body.put("requestedAt", a.requestedAt().toString());
        return post("/internal/authorizations", a.transactionId(), a.transactionId(), body, SwitchResult.class);
    }

    @Override
    public SwitchResult otp(UUID id, String otp) {
        return post("/internal/authorizations/" + id + "/otp", id, id, Map.of("otp", otp), SwitchResult.class);
    }

    @Override
    public SwitchResult status(UUID id) {
        return call(() -> client.get().uri("/internal/authorizations/{id}", id)
                .header(InternalTokenFilter.HEADER, token)
                .header("X-Correlation-Id", correlation(id))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw fail(res.getStatusCode().value(), res.getBody());
                })
                .body(SwitchResult.class));
    }

    @Override
    public SwitchResult capture(UUID id, long amountCents) {
        return post("/internal/captures/" + id, id, id, Map.of("amountCents", amountCents), SwitchResult.class);
    }

    @Override
    public SwitchResult cancel(UUID id, String reason) {
        return post("/internal/cancellations/" + id, id, id, Map.of("reason", reason), SwitchResult.class);
    }

    @Override
    public SwitchRefundResult refund(UUID refundId, UUID transactionId, long amountCents) {
        return post("/internal/refunds", transactionId, refundId,
                Map.of("refundId", refundId, "transactionId", transactionId, "amountCents", amountCents),
                SwitchRefundResult.class);
    }

    private <T> T post(String uri, UUID transactionId, UUID idempotencyKey, Object body, Class<T> type) {
        return call(() -> client.post().uri(uri)
                .header(InternalTokenFilter.HEADER, token)
                .header("X-Transaction-Id", transactionId.toString())
                .header("Idempotency-Key", idempotencyKey.toString())
                .header("X-Correlation-Id", correlation(transactionId))
                .body(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw fail(res.getStatusCode().value(), res.getBody());
                })
                .body(type));
    }

    private <T> T call(java.util.function.Supplier<T> action) {
        try {
            T result = action.get();
            if (result == null) {
                throw new SwitchUnavailableException("Réponse vide du switch");
            }
            return result;
        } catch (SwitchUnavailableException | SwitchRejectedException e) {
            throw e;
        } catch (RestClientException e) {
            // Seule la classe de l'erreur est journalisée.
            log.warn("Switch injoignable : {}", e.getClass().getSimpleName());
            throw new SwitchUnavailableException("Switch injoignable : " + e.getClass().getSimpleName());
        }
    }

    /** 5xx et 429 : on ne sait pas ce qui s'est passé, le paiement reste en attente. Les autres 4xx sont des refus nets. */
    private static RuntimeException fail(int status, java.io.InputStream body) {
        if (status >= 500 || status == 429 || status == 408) {
            return new SwitchUnavailableException("Switch en erreur : HTTP " + status);
        }
        return new SwitchRejectedException(readCode(body, status),
                "Le switch a refusé la demande (HTTP " + status + ")");
    }

    /** Code d'erreur stable de la réponse RFC 7807 du switch (champ « code »). Rien d'autre n'est conservé. */
    private static String readCode(java.io.InputStream body, int status) {
        try {
            JsonNode node = MAPPER.readTree(body);
            if (node != null && node.hasNonNull("code")) {
                return node.get("code").asText();
            }
        } catch (java.io.IOException | RuntimeException e) {
            // corps illisible : on garde le code générique ci-dessous
        }
        return "SWITCH_REJECTED_" + status;
    }

    private static String correlation(UUID transactionId) {
        String current = MDC.get("correlationId");
        return current == null ? transactionId.toString() : current;
    }
}
