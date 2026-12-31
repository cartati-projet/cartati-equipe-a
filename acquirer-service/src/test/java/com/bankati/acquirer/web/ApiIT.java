package com.bankati.acquirer.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.bankati.acquirer.support.AcquirerIT;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/** Interface HTTP : authentification, rôles, validation, absence de données sensibles. */
@AutoConfigureMockMvc
class ApiIT extends AcquirerIT {

    private static final String SECRET = "cle-de-test-uniquement-minimum-32-caracteres-0123456789";
    private static final String INTERNAL = "jeton-interne-de-test-uniquement";

    @Autowired
    private MockMvc mvc;

    private String jwt(UUID userId, String role) {
        return "Bearer " + Jwts.builder().subject(userId.toString()).claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 600_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private static String body(String amount) {
        return """
                {"amountCents":%s,"currency":"MAD","channel":"ONLINE",
                 "card":{"number":"4000001234567893","expiryMonth":12,"expiryYear":2029,"cvv":"123"}}
                """.formatted(amount);
    }

    @Test
    void creating_a_payment_requires_a_valid_merchant_token() throws Exception {
        mvc.perform(post("/api/acquirer/payments").contentType(MediaType.APPLICATION_JSON).content(body("1000")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/acquirer/payments").header("Authorization", "Bearer faux")
                        .contentType(MediaType.APPLICATION_JSON).content(body("1000")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/acquirer/payments").header("Authorization", jwt(UUID.randomUUID(), "CLIENT"))
                        .contentType(MediaType.APPLICATION_JSON).content(body("1000")))
                .andExpect(status().isForbidden());
    }

    @Test
    void a_merchant_creates_and_reads_a_payment_and_the_card_number_is_never_returned() throws Exception {
        UUID merchant = UUID.randomUUID();
        String response = mvc.perform(post("/api/acquirer/payments").header("Authorization", jwt(merchant, "MERCHANT"))
                        .contentType(MediaType.APPLICATION_JSON).content(body("1250")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CAPTUREE"))
                .andExpect(jsonPath("$.cardMasked").value("400000******7893"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("4000001234567893"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("cvv"))))
                .andReturn().getResponse().getContentAsString();
        String id = com.fasterxml.jackson.databind.json.JsonMapper.builder().build().readTree(response).get("transactionId").asText();

        mvc.perform(get("/api/acquirer/payments/" + id).header("Authorization", jwt(merchant, "MERCHANT")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/acquirer/payments/" + id).header("Authorization", jwt(UUID.randomUUID(), "MERCHANT")))
                .andExpect(status().isNotFound());
    }

    @Test
    void the_cvv_is_required_except_for_a_wallet_payment() throws Exception {
        String card = "\"card\":{\"number\":\"4000001234567893\",\"expiryMonth\":12,\"expiryYear\":2029}";
        String online = "{\"amountCents\":1000,\"currency\":\"MAD\",\"channel\":\"ONLINE\"," + card + "}";
        String wallet = "{\"amountCents\":1000,\"currency\":\"MAD\",\"channel\":\"WALLET\"," + card + "}";
        String token = jwt(UUID.randomUUID(), "MERCHANT");
        mvc.perform(post("/api/acquirer/payments").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(online))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/acquirer/payments").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(wallet))
                .andExpect(status().isOk());
    }

    @Test
    void a_wallet_token_is_accepted_only_for_the_wallet_channel_and_never_with_a_card() throws Exception {
        String token = "wt_" + "a".repeat(43);
        String wallet = "{\"amountCents\":1000,\"currency\":\"MAD\",\"channel\":\"WALLET\",\"walletToken\":\"" + token + "\"}";
        String terminal = "{\"amountCents\":1000,\"currency\":\"MAD\",\"channel\":\"TERMINAL\",\"walletToken\":\"" + token + "\"}";
        String both = "{\"amountCents\":1000,\"currency\":\"MAD\",\"channel\":\"WALLET\",\"walletToken\":\"" + token
                + "\",\"card\":{\"number\":\"4000001234567893\",\"expiryMonth\":12,\"expiryYear\":2029}}";
        String auth = jwt(UUID.randomUUID(), "MERCHANT");
        mvc.perform(post("/api/acquirer/payments").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(wallet))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cardMasked").value("WALLET"))
                .andExpect(content().string(Matchers.not(Matchers.containsString(token))));
        mvc.perform(post("/api/acquirer/payments").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(terminal))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/acquirer/payments").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content(both))
                .andExpect(status().isBadRequest());
    }

    @Test
    void a_decimal_amount_and_a_bad_card_are_rejected() throws Exception {
        String token = jwt(UUID.randomUUID(), "MERCHANT");
        mvc.perform(post("/api/acquirer/payments").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body("10.5")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/acquirer/payments").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("1000").replace("4000001234567893", "1234")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/acquirer/payments").header("Authorization", token).header("Idempotency-Key", "pas-un-uuid")
                        .contentType(MediaType.APPLICATION_JSON).content(body("1000")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void internal_endpoints_require_the_internal_token() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(post("/internal/payments/" + id + "/cancel").header("X-Merchant-Id", UUID.randomUUID().toString()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/internal/payments/" + id + "/cancel").header("X-Internal-Token", INTERNAL)
                        .header("X-Merchant-Id", UUID.randomUUID().toString()))
                .andExpect(status().isNotFound());
    }
}
