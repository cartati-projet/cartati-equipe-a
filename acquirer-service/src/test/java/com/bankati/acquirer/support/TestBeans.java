package com.bankati.acquirer.support;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.bankati.acquirer.client.SwitchClient;
import com.bankati.acquirer.client.SwitchRefundResult;
import com.bankati.acquirer.client.SwitchRejectedException;
import com.bankati.acquirer.client.SwitchResult;
import com.bankati.acquirer.client.SwitchUnavailableException;

/** Beans de test : horloge contrôlable et faux switch programmable (pas de vrai réseau). */
@TestConfiguration
public class TestBeans {

    public static final Instant BASE_TIME = Instant.parse("2026-12-22T10:00:00Z");

    @Bean
    @Primary
    public TestClock testClock() {
        return new TestClock(BASE_TIME);
    }

    @Bean
    @Primary
    public FakeSwitch fakeSwitch() {
        return new FakeSwitch();
    }

    /**
     * Un switch idempotent, comme le vrai : la même demande reçue deux fois ne « débite » qu'une fois.
     * « debits » compte les débits réels, pour prouver l'absence de double débit.
     */
    public static class FakeSwitch implements SwitchClient {

        public enum Mode { APPROVE, DECLINE, ASK_OTP, DOWN, LOST_RESPONSE }

        private final Map<UUID, String> states = new ConcurrentHashMap<>();
        private final Map<UUID, Long> amounts = new ConcurrentHashMap<>();
        private final Map<UUID, SwitchRefundResult> refunds = new ConcurrentHashMap<>();
        private final AtomicInteger authorizeCalls = new AtomicInteger();
        private final AtomicInteger debits = new AtomicInteger();
        private final AtomicInteger refundDebits = new AtomicInteger();
        private volatile Mode mode = Mode.APPROVE;
        private volatile String declineCode = "SOLDE_INSUFFISANT";
        private volatile boolean captureDown;
        private volatile boolean refundDown;
        private volatile boolean forgetEverything;

        public void reset() {
            states.clear();
            amounts.clear();
            refunds.clear();
            authorizeCalls.set(0);
            debits.set(0);
            refundDebits.set(0);
            mode = Mode.APPROVE;
            declineCode = "SOLDE_INSUFFISANT";
            captureDown = false;
            refundDown = false;
            forgetEverything = false;
        }

        public void mode(Mode mode) { this.mode = mode; }
        public void decline(String code) { this.declineCode = code; this.mode = Mode.DECLINE; }
        public void captureDown(boolean down) { this.captureDown = down; }
        public void refundDown(boolean down) { this.refundDown = down; }
        public int authorizeCalls() { return authorizeCalls.get(); }

        /** Dernière demande reçue : permet de vérifier ce qui part vers le switch (carte ou jeton). */
        public volatile Authorization lastAuthorization;
        public int debits() { return debits.get(); }
        public int refundDebits() { return refundDebits.get(); }
        /** Le switch n'a jamais vu la demande (pour tester le statut introuvable). */
        public void forget() { this.forgetEverything = true; states.clear(); }

        private SwitchResult result(UUID id, String status, String decline, boolean otp) {
            return new SwitchResult(id, status, decline, otp, "AUTH" + id.toString().substring(0, 6), Instant.now());
        }

        @Override
        public synchronized SwitchResult authorize(Authorization a) {
            authorizeCalls.incrementAndGet();
            lastAuthorization = a;
            if (mode == Mode.DOWN) {
                throw new SwitchUnavailableException("panne simulée");
            }
            String known = states.get(a.transactionId());
            if (known == null) {
                switch (mode) {
                    case DECLINE -> states.put(a.transactionId(), "REFUSEE");
                    case ASK_OTP -> states.put(a.transactionId(), "EN_ATTENTE");
                    default -> {
                        states.put(a.transactionId(), "AUTORISEE");
                        debits.incrementAndGet();
                    }
                }
                amounts.put(a.transactionId(), a.amountCents());
            }
            if (mode == Mode.LOST_RESPONSE) {
                // la banque a traité, mais la réponse n'arrive jamais
                throw new SwitchUnavailableException("réponse perdue simulée");
            }
            return status(a.transactionId());
        }

        @Override
        public SwitchResult otp(UUID id, String otp) {
            if (mode == Mode.DOWN) {
                throw new SwitchUnavailableException("panne simulée");
            }
            if (!"EN_ATTENTE".equals(states.get(id))) {
                return status(id);
            }
            if ("123456".equals(otp)) {
                states.put(id, "AUTORISEE");
                debits.incrementAndGet();
            } else {
                states.put(id, "REFUSEE"); // un seul essai
            }
            return status(id);
        }

        @Override
        public SwitchResult status(UUID id) {
            String s = states.get(id);
            if (s == null || forgetEverything) {
                throw new SwitchRejectedException("TRANSACTION_NOT_FOUND", "inconnu");
            }
            return switch (s) {
                case "REFUSEE" -> result(id, s, mode == Mode.DECLINE ? declineCode : "OTP_INVALIDE", false);
                case "EN_ATTENTE" -> result(id, s, null, true);
                default -> result(id, s, null, false);
            };
        }

        @Override
        public SwitchResult capture(UUID id, long amountCents) {
            if (captureDown) {
                throw new SwitchUnavailableException("capture indisponible");
            }
            if ("AUTORISEE".equals(states.get(id))) {
                states.put(id, "CAPTUREE");
            }
            return status(id);
        }

        @Override
        public SwitchResult cancel(UUID id, String reason) {
            String s = states.get(id);
            if ("CAPTUREE".equals(s)) {
                throw new SwitchRejectedException("INVALID_STATE_TRANSITION", "capturé");
            }
            if (s != null && !"REFUSEE".equals(s)) {
                states.put(id, "ANNULEE");
            }
            return status(id);
        }

        @Override
        public SwitchRefundResult refund(UUID refundId, UUID transactionId, long amountCents) {
            if (refundDown) {
                throw new SwitchUnavailableException("remboursement indisponible");
            }
            return refunds.computeIfAbsent(refundId, k -> {
                refundDebits.incrementAndGet();
                return new SwitchRefundResult(refundId, transactionId, amountCents, "DONE");
            });
        }
    }
}
