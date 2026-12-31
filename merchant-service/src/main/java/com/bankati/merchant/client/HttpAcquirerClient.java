package com.bankati.merchant.client;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bankati.merchant.config.InternalTokenFilter;
import com.bankati.merchant.config.MerchantProperties;
import com.bankati.merchant.exception.ApiException;
import com.bankati.merchant.exception.Errors;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Appelle /internal/payments/** d'acquirer-service. Une erreur claire de l'acquéreur (404, 409...) est rendue telle
 * quelle, avec son code ; une panne (délai, 5xx) devient un 503 : la même demande peut être renvoyée sans risque.
 */
@Component
public class HttpAcquirerClient implements AcquirerClient {

    private static final Logger log = LoggerFactory.getLogger(HttpAcquirerClient.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final RestClient client;
    private final String token;

    public HttpAcquirerClient(RestClient.Builder builder, MerchantProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) properties.acquirer().connectTimeout().toMillis());
        factory.setReadTimeout((int) properties.acquirer().readTimeout().toMillis());
        this.client = builder.baseUrl(properties.acquirerServiceUrl()).requestFactory(factory).build();
        this.token = properties.internalToken();
    }

    @Override
    public JsonNode cancel(UUID merchantId, UUID id) {
        return call(() -> client.post().uri("/internal/payments/{id}/cancel", id)
                .header(InternalTokenFilter.HEADER, token).header("X-Merchant-Id", merchantId.toString())
                .retrieve().onStatus(HttpStatusCode::isError, (q, r) -> { throw fail(r.getStatusCode(), r.getBody()); })
                .body(JsonNode.class));
    }

    @Override
    public JsonNode capture(UUID merchantId, UUID id) {
        return call(() -> client.post().uri("/internal/payments/{id}/capture", id)
                .header(InternalTokenFilter.HEADER, token).header("X-Merchant-Id", merchantId.toString())
                .retrieve().onStatus(HttpStatusCode::isError, (q, r) -> { throw fail(r.getStatusCode(), r.getBody()); })
                .body(JsonNode.class));
    }

    @Override
    public JsonNode refund(UUID merchantId, UUID id, UUID refundId, long amountCents) {
        return call(() -> client.post().uri("/internal/payments/{id}/refunds", id)
                .header(InternalTokenFilter.HEADER, token).header("X-Merchant-Id", merchantId.toString())
                .header("Idempotency-Key", refundId.toString())
                .body(Map.of("amountCents", amountCents))
                .retrieve().onStatus(HttpStatusCode::isError, (q, r) -> { throw fail(r.getStatusCode(), r.getBody()); })
                .body(JsonNode.class));
    }

    private JsonNode call(java.util.function.Supplier<JsonNode> action) {
        try {
            JsonNode node = action.get();
            if (node == null) {
                throw Errors.acquirerUnavailable();
            }
            return node;
        } catch (ApiException e) {
            throw e;
        } catch (RestClientException e) {
            log.warn("Acquéreur injoignable : {}", e.getClass().getSimpleName());
            throw Errors.acquirerUnavailable();
        }
    }

    private static RuntimeException fail(HttpStatusCode status, java.io.InputStream body) {
        if (status.is5xxServerError() || status.value() == 429 || status.value() == 408) {
            return Errors.acquirerUnavailable();
        }
        String code = "ACQUIRER_REJECTED";
        String message = "L'acquéreur a refusé la demande";
        try {
            JsonNode node = MAPPER.readTree(body);
            if (node != null && node.hasNonNull("code")) {
                code = node.get("code").asText();
            }
            if (node != null && node.hasNonNull("detail")) {
                message = node.get("detail").asText();
            }
        } catch (java.io.IOException | RuntimeException e) {
            // corps illisible : codes génériques ci-dessus
        }
        return new ApiException(code, HttpStatus.valueOf(status.value()), message);
    }
}
