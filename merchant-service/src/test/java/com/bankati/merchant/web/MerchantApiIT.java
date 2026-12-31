package com.bankati.merchant.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.bankati.merchant.support.MerchantIT;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@AutoConfigureMockMvc
class MerchantApiIT extends MerchantIT {

    private static final String SECRET = "cle-de-test-uniquement-minimum-32-caracteres-0123456789";

    @Autowired MockMvc mvc;

    private String jwt(UUID userId, String role) {
        return "Bearer " + Jwts.builder().subject(userId.toString()).claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 600_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    @Test
    void endpoints_need_a_merchant_token() throws Exception {
        mvc.perform(get("/api/merchant/transactions")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/merchant/transactions").header("Authorization", jwt(UUID.randomUUID(), "CLIENT")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/merchant/transactions").header("Authorization", jwt(UUID.randomUUID(), "MERCHANT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void refund_and_cancel_are_delegated_with_the_merchant_identity_and_only_for_own_transactions() throws Exception {
        UUID merchant = UUID.randomUUID();
        UUID tx = UUID.randomUUID();
        projection.apply(event(tx, merchant, "CAPTUREE", 100_00, 0, 1, Instant.parse("2026-12-22T10:00:00Z")));
        UUID refundKey = UUID.randomUUID();

        mvc.perform(post("/api/merchant/transactions/" + tx + "/refund").header("Authorization", jwt(merchant, "MERCHANT"))
                        .header("Idempotency-Key", refundKey.toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amountCents\":4000}"))
                .andExpect(status().isOk());
        assertThat(acquirer.lastMerchant).isEqualTo(merchant);
        assertThat(acquirer.lastRefundId).isEqualTo(refundKey);
        assertThat(acquirer.lastAmount).isEqualTo(4000);

        UUID stranger = UUID.randomUUID();
        acquirer.lastCall = null;
        mvc.perform(post("/api/merchant/transactions/" + tx + "/cancel").header("Authorization", jwt(stranger, "MERCHANT")))
                .andExpect(status().isNotFound());
        assertThat(acquirer.lastCall).isNull(); // l'acquéreur n'a même pas été appelé

        mvc.perform(post("/api/merchant/transactions/" + tx + "/refund").header("Authorization", jwt(merchant, "MERCHANT"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amountCents\":10.5}"))
                .andExpect(status().isBadRequest());
    }
}
