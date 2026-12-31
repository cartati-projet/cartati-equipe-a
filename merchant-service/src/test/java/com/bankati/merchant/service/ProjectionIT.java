package com.bankati.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.bankati.merchant.dto.DailyStatement;
import com.bankati.merchant.dto.TransactionView;
import com.bankati.merchant.exception.ApiException;
import com.bankati.merchant.support.MerchantIT;

class ProjectionIT extends MerchantIT {

    @Autowired MerchantQueryService queries;

    private static final Instant T0 = Instant.parse("2026-12-22T10:00:00Z");

    @Test
    void events_build_the_transaction_and_a_later_one_replaces_it() {
        UUID m = UUID.randomUUID();
        UUID tx = UUID.randomUUID();
        projection.apply(event(tx, m, "EN_ATTENTE", 10_00, 0, 0, T0));
        projection.apply(event(tx, m, "AUTORISEE", 10_00, 0, 1, T0));
        projection.apply(event(tx, m, "CAPTUREE", 10_00, 0, 2, T0));
        assertThat(queries.get(m, tx).status()).isEqualTo("CAPTUREE");
    }

    @Test
    void a_replayed_or_late_event_never_moves_a_transaction_backwards() {
        UUID m = UUID.randomUUID();
        UUID tx = UUID.randomUUID();
        projection.apply(event(tx, m, "CAPTUREE", 10_00, 0, 2, T0));
        assertThat(projection.apply(event(tx, m, "CAPTUREE", 10_00, 0, 2, T0))).isFalse(); // rejoué
        assertThat(projection.apply(event(tx, m, "AUTORISEE", 10_00, 0, 1, T0))).isFalse(); // en retard
        assertThat(queries.get(m, tx).status()).isEqualTo("CAPTUREE");
    }

    @Test
    void a_merchant_only_sees_its_own_transactions() {
        UUID owner = UUID.randomUUID();
        UUID tx = UUID.randomUUID();
        projection.apply(event(tx, owner, "CAPTUREE", 10_00, 0, 1, T0));
        UUID stranger = UUID.randomUUID();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> queries.get(stranger, tx))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo("TRANSACTION_NOT_FOUND");
        assertThat(queries.list(stranger, null, null, null, 0, 20).items()).isEmpty();
        assertThat(queries.list(owner, null, null, null, 0, 20).items()).extracting(TransactionView::transactionId)
                .containsExactly(tx);
    }

    @Test
    void list_filters_by_status_and_dates() {
        UUID m = UUID.randomUUID();
        projection.apply(event(UUID.randomUUID(), m, "CAPTUREE", 10_00, 0, 1, T0));
        projection.apply(event(UUID.randomUUID(), m, "REFUSEE", 20_00, 0, 1, T0));
        projection.apply(event(UUID.randomUUID(), m, "CAPTUREE", 30_00, 0, 1, T0.plusSeconds(3 * 86400)));

        assertThat(queries.list(m, null, null, null, 0, 20).totalItems()).isEqualTo(3);
        assertThat(queries.list(m, null, null, "CAPTUREE", 0, 20).totalItems()).isEqualTo(2);
        assertThat(queries.list(m, LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 22), null, 0, 20).totalItems()).isEqualTo(2);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> queries.list(m, null, null, "BIDON", 0, 20))
                .isInstanceOf(ApiException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> queries.list(m, null, null, null, 0, 1000))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void daily_statement_adds_up_in_integer_cents() {
        UUID m = UUID.randomUUID();
        projection.apply(event(UUID.randomUUID(), m, "CAPTUREE", 100_00, 0, 1, T0));
        projection.apply(event(UUID.randomUUID(), m, "REMBOURSEE", 50_00, 50_00, 2, T0));
        projection.apply(event(UUID.randomUUID(), m, "CAPTUREE", 25_50, 5_00, 1, T0)); // remboursement partiel
        projection.apply(event(UUID.randomUUID(), m, "REFUSEE", 999_00, 0, 1, T0));   // ne compte pas
        projection.apply(event(UUID.randomUUID(), m, "CAPTUREE", 77_00, 0, 1, T0.plusSeconds(86400))); // autre jour

        DailyStatement s = queries.daily(m, LocalDate.of(2026, 12, 22));
        assertThat(s.transactionCount()).isEqualTo(4);
        assertThat(s.capturedCents()).isEqualTo(100_00 + 50_00 + 25_50);
        assertThat(s.refundedCents()).isEqualTo(50_00 + 5_00);
        assertThat(s.netCents()).isEqualTo(s.capturedCents() - s.refundedCents());
        assertThat(s.countByStatus().get("REFUSEE")).isEqualTo(1L);
        assertThat(s.countByStatus().get("CAPTUREE")).isEqualTo(2L);
    }
}
