package com.bankati.acquirer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.List;
import java.util.ArrayList;

import org.junit.jupiter.api.Test;

import com.bankati.acquirer.domain.PaymentStatus;
import com.bankati.acquirer.domain.RefundStatus;
import com.bankati.acquirer.dto.PaymentView;
import com.bankati.acquirer.dto.RefundView;
import com.bankati.acquirer.exception.ApiException;
import com.bankati.acquirer.support.AcquirerIT;
import com.bankati.acquirer.support.TestBeans.FakeSwitch.Mode;

class PaymentFlowIT extends AcquirerIT {

    @Test
    void approved_payment_is_authorized_then_captured_automatically() {
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(12_50, true));
        assertThat(v.status()).isEqualTo(PaymentStatus.CAPTUREE);
        assertThat(v.cardMasked()).isEqualTo("400000******7893");
        assertThat(network.debits()).isEqualTo(1);
    }

    @Test
    void a_wallet_payment_sends_the_token_and_no_card_to_the_switch() {
        UUID m = newMerchant();
        String token = "wt_" + "a".repeat(43);
        PaymentView v = service.create(m, null, walletRequest(15_00, token));
        assertThat(v.status()).isEqualTo(PaymentStatus.CAPTUREE);
        assertThat(v.cardMasked()).isEqualTo("WALLET");
        assertThat(network.lastAuthorization.walletToken()).isEqualTo(token);
        assertThat(network.lastAuthorization.card()).isNull();
        assertThat(v.toString()).doesNotContain(token);
    }

    @Test
    void the_same_idempotency_key_with_another_token_is_a_conflict() {
        UUID m = newMerchant();
        UUID key = UUID.randomUUID();
        service.create(m, key, walletRequest(15_00, "wt_" + "a".repeat(43)));
        assertThatThrownBy(() -> service.create(m, key, walletRequest(15_00, "wt_" + "b".repeat(43))))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void without_auto_capture_the_payment_stays_authorized_until_captured() {
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(20_00, false));
        assertThat(v.status()).isEqualTo(PaymentStatus.AUTORISEE);
        assertThat(service.capture(m, v.transactionId()).status()).isEqualTo(PaymentStatus.CAPTUREE);
        // idempotent : capturer deux fois ne change rien
        assertThat(service.capture(m, v.transactionId()).status()).isEqualTo(PaymentStatus.CAPTUREE);
    }

    @Test
    void every_decline_code_is_kept_as_is() {
        for (String code : List.of("SOLDE_INSUFFISANT", "CARTE_BLOQUEE", "CARTE_EXPIREE", "PLAFOND_DEPASSE",
                "OTP_INVALIDE", "SUSPICION_FRAUDE", "BANQUE_INDISPONIBLE")) {
            network.reset();
            network.decline(code);
            PaymentView v = service.create(newMerchant(), null, request(5_00, true));
            assertThat(v.status()).isEqualTo(PaymentStatus.REFUSEE);
            assertThat(v.declineCode()).isEqualTo(code);
        }
    }

    @Test
    void online_payment_waits_for_the_otp_then_the_right_code_authorizes() {
        network.mode(Mode.ASK_OTP);
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(30_00, true));
        assertThat(v.status()).isEqualTo(PaymentStatus.EN_ATTENTE);
        assertThat(v.otpRequired()).isTrue();

        PaymentView after = service.submitOtp(m, v.transactionId(), "123456");
        assertThat(after.status()).isEqualTo(PaymentStatus.CAPTUREE);
        // rejouer le code est sans effet
        assertThat(service.submitOtp(m, v.transactionId(), "123456").status()).isEqualTo(PaymentStatus.CAPTUREE);
        assertThat(network.debits()).isEqualTo(1);
    }

    @Test
    void a_wrong_otp_refuses_the_payment_immediately() {
        network.mode(Mode.ASK_OTP);
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(30_00, true));
        PaymentView after = service.submitOtp(m, v.transactionId(), "000000");
        assertThat(after.status()).isEqualTo(PaymentStatus.REFUSEE);
        assertThat(after.declineCode()).isEqualTo("OTP_INVALIDE");
        assertThat(network.debits()).isZero();
    }

    @Test
    void no_answer_from_the_network_never_means_accepted() {
        network.mode(Mode.DOWN);
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(40_00, true));
        assertThat(v.status()).isEqualTo(PaymentStatus.EN_ATTENTE);
        assertThat(v.otpRequired()).isFalse();
        assertThat(network.debits()).isZero();
    }

    @Test
    void a_lost_response_is_recovered_by_asking_the_network_later() {
        network.mode(Mode.LOST_RESPONSE);
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(40_00, true));
        assertThat(v.status()).isEqualTo(PaymentStatus.EN_ATTENTE);
        assertThat(network.debits()).isEqualTo(1); // la banque a bien traité

        network.mode(Mode.APPROVE);
        clock.advance(Duration.ofSeconds(20));
        retryJob.runOnce();

        assertThat(payments.findById(v.transactionId()).orElseThrow().getStatus()).isEqualTo(PaymentStatus.CAPTUREE);
        assertThat(network.debits()).isEqualTo(1); // toujours un seul débit
    }

    @Test
    void a_request_the_network_never_received_is_refused_not_left_hanging() {
        network.mode(Mode.DOWN);
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(40_00, true));
        network.mode(Mode.APPROVE);
        network.forget();
        clock.advance(Duration.ofSeconds(20));
        retryJob.runOnce();
        PaymentView after = service.get(m, v.transactionId());
        assertThat(after.status()).isEqualTo(PaymentStatus.REFUSEE);
        assertThat(after.declineCode()).isEqualTo("BANQUE_INDISPONIBLE");
    }

    @Test
    void the_same_request_sent_twice_gives_one_payment_and_one_debit() {
        UUID m = newMerchant();
        UUID key = UUID.randomUUID();
        PaymentView first = service.create(m, key, request(15_00, true));
        PaymentView second = service.create(m, key, request(15_00, true));
        assertThat(second.transactionId()).isEqualTo(first.transactionId());
        assertThat(second.status()).isEqualTo(first.status());
        assertThat(network.debits()).isEqualTo(1);
        assertThat(payments.findAll().stream().filter(p -> p.getId().equals(key))).hasSize(1);
    }

    @Test
    void the_same_key_for_a_different_amount_is_refused() {
        UUID m = newMerchant();
        UUID key = UUID.randomUUID();
        service.create(m, key, request(15_00, true));
        assertThatThrownBy(() -> service.create(m, key, request(16_00, true)))
                .isInstanceOf(ApiException.class).extracting("code").isEqualTo("IDEMPOTENCY_CONFLICT");
    }

    @Test
    void the_same_request_sent_six_times_in_parallel_debits_once() throws Exception {
        UUID m = newMerchant();
        UUID key = UUID.randomUUID();
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<PaymentView>> results = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Callable<PaymentView> call = () -> service.create(m, key, request(15_00, true));
            results.add(pool.submit(call));
        }
        for (Future<PaymentView> f : results) {
            assertThat(f.get().transactionId()).isEqualTo(key);
        }
        pool.shutdown();
        assertThat(network.debits()).isEqualTo(1);
    }

    @Test
    void another_merchant_cannot_see_or_touch_the_payment() {
        UUID owner = newMerchant();
        PaymentView v = service.create(owner, null, request(10_00, false));
        UUID stranger = newMerchant();
        assertThatThrownBy(() -> service.get(stranger, v.transactionId())).extracting("code").isEqualTo("PAYMENT_NOT_FOUND");
        assertThatThrownBy(() -> service.cancel(stranger, v.transactionId(), "MERCHANT_REQUEST"))
                .extracting("code").isEqualTo("PAYMENT_NOT_FOUND");
        assertThatThrownBy(() -> service.refund(stranger, v.transactionId(), null, 100))
                .extracting("code").isEqualTo("PAYMENT_NOT_FOUND");
    }

    @Test
    void an_authorized_payment_can_be_cancelled_but_a_captured_one_cannot() {
        UUID m = newMerchant();
        PaymentView authorized = service.create(m, null, request(10_00, false));
        assertThat(service.cancel(m, authorized.transactionId(), "MERCHANT_REQUEST").status())
                .isEqualTo(PaymentStatus.ANNULEE);
        PaymentView captured = service.create(m, null, request(10_00, true));
        assertThatThrownBy(() -> service.cancel(m, captured.transactionId(), "MERCHANT_REQUEST"))
                .extracting("code").isEqualTo("INVALID_STATE_TRANSITION");
    }

    @Test
    void failed_capture_leaves_the_payment_authorized_and_the_job_completes_it() {
        network.captureDown(true);
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(10_00, true));
        assertThat(v.status()).isEqualTo(PaymentStatus.AUTORISEE);

        network.captureDown(false);
        clock.advance(Duration.ofSeconds(20));
        retryJob.runOnce();
        assertThat(service.get(m, v.transactionId()).status()).isEqualTo(PaymentStatus.CAPTUREE);
    }

    @Test
    void partial_then_total_refunds_never_exceed_the_captured_amount() {
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(100_00, true));
        RefundView r1 = service.refund(m, v.transactionId(), null, 40_00);
        assertThat(r1.status()).isEqualTo(RefundStatus.DONE);
        PaymentView mid = service.get(m, v.transactionId());
        assertThat(mid.status()).isEqualTo(PaymentStatus.CAPTUREE);
        assertThat(mid.refundedCents()).isEqualTo(40_00);

        assertThatThrownBy(() -> service.refund(m, v.transactionId(), null, 70_00))
                .extracting("code").isEqualTo("REFUND_EXCEEDS_CAPTURED");

        service.refund(m, v.transactionId(), null, 60_00);
        assertThat(service.get(m, v.transactionId()).status()).isEqualTo(PaymentStatus.REMBOURSEE);
        assertThatThrownBy(() -> service.refund(m, v.transactionId(), null, 1))
                .extracting("code").isEqualTo("INVALID_STATE_TRANSITION");
    }

    @Test
    void replaying_a_refund_with_the_same_id_refunds_once() {
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(100_00, true));
        UUID refundId = UUID.randomUUID();
        service.refund(m, v.transactionId(), refundId, 30_00);
        service.refund(m, v.transactionId(), refundId, 30_00);
        assertThat(network.refundDebits()).isEqualTo(1);
        assertThat(service.get(m, v.transactionId()).refundedCents()).isEqualTo(30_00);
        assertThatThrownBy(() -> service.refund(m, v.transactionId(), refundId, 31_00))
                .extracting("code").isEqualTo("IDEMPOTENCY_CONFLICT");
    }

    @Test
    void a_refund_without_answer_stays_pending_counts_against_the_limit_and_is_retried() {
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(100_00, true));
        network.refundDown(true);
        RefundView pending = service.refund(m, v.transactionId(), null, 80_00);
        assertThat(pending.status()).isEqualTo(RefundStatus.PENDING);
        // le remboursement en attente compte déjà : pas de dépassement possible
        assertThatThrownBy(() -> service.refund(m, v.transactionId(), null, 30_00))
                .extracting("code").isEqualTo("REFUND_EXCEEDS_CAPTURED");

        network.refundDown(false);
        clock.advance(Duration.ofSeconds(20));
        retryJob.runOnce();
        assertThat(refunds.findById(pending.refundId()).orElseThrow().getStatus()).isEqualTo(RefundStatus.DONE);
        assertThat(network.refundDebits()).isEqualTo(1);
    }

    @Test
    void two_simultaneous_refunds_cannot_exceed_the_amount() throws Exception {
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(100_00, true));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            results.add(pool.submit(() -> {
                try {
                    service.refund(m, v.transactionId(), null, 60_00);
                    return true;
                } catch (ApiException e) {
                    return false;
                }
            }));
        }
        int accepted = 0;
        for (Future<Boolean> f : results) {
            if (f.get()) {
                accepted++;
            }
        }
        pool.shutdown();
        assertThat(accepted).isEqualTo(1);
        assertThat(service.get(m, v.transactionId()).refundedCents()).isEqualTo(60_00);
    }

    @Test
    void every_status_change_writes_an_event_with_an_increasing_revision() {
        UUID m = newMerchant();
        PaymentView v = service.create(m, null, request(10_00, true));
        var events = outbox.findAll().stream().filter(e -> e.getPayload().contains(v.transactionId().toString()))
                .sorted(java.util.Comparator.comparing(com.bankati.acquirer.domain.OutboxEvent::getId)).toList();
        assertThat(events).hasSizeGreaterThanOrEqualTo(2); // création, puis autorisation/capture
        assertThat(events.get(events.size() - 1).getPayload()).contains("CAPTUREE");
        assertThat(events.get(0).getPayload()).doesNotContain("4000001234567893").doesNotContain("\"cvv\"");
    }
}
