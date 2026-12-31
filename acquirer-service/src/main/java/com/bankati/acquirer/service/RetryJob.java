package com.bankati.acquirer.service;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.bankati.acquirer.config.AcquirerProperties;
import com.bankati.acquirer.domain.PaymentStatus;
import com.bankati.acquirer.domain.RefundStatus;
import com.bankati.acquirer.repository.PaymentRepository;
import com.bankati.acquirer.repository.RefundRepository;

/**
 * Rattrape ce qui n'a pas abouti : paiements sans réponse (on demande leur état au switch), captures différées,
 * remboursements en attente (renvoyés avec le même refundId). Chaque tentative laisse une trace dans « attempts ».
 */
@Component
public class RetryJob {

    private static final Logger log = LoggerFactory.getLogger(RetryJob.class);

    private final PaymentService service;
    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final AcquirerProperties props;
    private final Clock clock;

    public RetryJob(PaymentService service, PaymentRepository payments, RefundRepository refunds,
                    AcquirerProperties props, Clock clock) {
        this.service = service;
        this.payments = payments;
        this.refunds = refunds;
        this.props = props;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${acquirer.jobs.interval-ms:30000}")
    public void run() {
        if (props.jobs().enabled()) {
            runOnce();
        }
    }

    /** Une passe (publique pour les tests). */
    public int runOnce() {
        var before = clock.instant().minus(props.jobs().pendingAfter());
        int handled = 0;
        List<UUID> pending = payments.findWithoutAnswer(PaymentStatus.EN_ATTENTE, before);
        for (UUID id : pending) {
            guard(() -> service.refreshPending(id));
            handled++;
        }
        for (UUID id : payments.findAuthorizedToCapture(PaymentStatus.AUTORISEE, before)) {
            guard(() -> service.retryCapture(id));
            handled++;
        }
        for (var refund : refunds.findByStatusOrderByCreatedAt(RefundStatus.PENDING)) {
            if (refund.getCreatedAt().isBefore(before)) {
                guard(() -> service.sendRefund(refund));
                handled++;
            }
        }
        return handled;
    }

    private void guard(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            // Un paiement en erreur ne doit pas empêcher de traiter les autres.
            log.warn("Reprise en échec : {}", e.getClass().getSimpleName());
        }
    }
}
