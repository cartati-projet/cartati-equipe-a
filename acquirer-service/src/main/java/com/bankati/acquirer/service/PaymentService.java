package com.bankati.acquirer.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.bankati.acquirer.client.SwitchClient;
import com.bankati.acquirer.client.SwitchRefundResult;
import com.bankati.acquirer.client.SwitchRejectedException;
import com.bankati.acquirer.client.SwitchResult;
import com.bankati.acquirer.client.SwitchUnavailableException;
import com.bankati.acquirer.config.AcquirerProperties;
import com.bankati.acquirer.domain.OutboxEvent;
import com.bankati.acquirer.domain.Payment;
import com.bankati.acquirer.domain.PaymentStatus;
import com.bankati.acquirer.domain.Refund;
import com.bankati.acquirer.domain.RefundStatus;
import com.bankati.acquirer.dto.CreatePaymentRequest;
import com.bankati.acquirer.dto.PaymentEvent;
import com.bankati.acquirer.dto.PaymentView;
import com.bankati.acquirer.dto.RefundView;
import com.bankati.acquirer.exception.ApiException;
import com.bankati.acquirer.exception.Errors;
import com.bankati.acquirer.repository.OutboxRepository;
import com.bankati.acquirer.repository.PaymentRepository;
import com.bankati.acquirer.repository.RefundRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.http.HttpStatus;

/**
 * Cœur de l'acquéreur. Principes :
 * <ul>
 *   <li>l'appel au switch se fait HORS transaction (jamais de connexion de base bloquée pendant 8 s) ;</li>
 *   <li>le paiement est écrit AVANT l'appel : s'il y a un plantage ou un délai dépassé, il reste EN_ATTENTE,
 *       jamais « accepté par défaut » ;</li>
 *   <li>chaque changement de statut écrit son événement dans la table outbox, dans la même transaction ;</li>
 *   <li>une réponse en retard ou rejouée ne fait jamais reculer un paiement (voir Payment#apply).</li>
 * </ul>
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final OutboxRepository outbox;
    private final SwitchClient network;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final ObjectMapper mapper;
    private final Fingerprint fingerprint;
    private final AcquirerProperties props;

    public PaymentService(PaymentRepository payments, RefundRepository refunds, OutboxRepository outbox,
                          SwitchClient network, TransactionTemplate tx, Clock clock, ObjectMapper mapper,
                          Fingerprint fingerprint, AcquirerProperties props) {
        this.payments = payments;
        this.refunds = refunds;
        this.outbox = outbox;
        this.network = network;
        this.tx = tx;
        this.clock = clock;
        this.mapper = mapper;
        this.fingerprint = fingerprint;
        this.props = props;
    }

    // ------------------------------------------------------------------ création

    public PaymentView create(UUID merchantId, UUID idempotencyKey, CreatePaymentRequest request) {
        UUID id = idempotencyKey != null ? idempotencyKey : UUID.randomUUID();
        MDC.put("transactionId", id.toString());
        String fp = fingerprint.of(merchantId, request);

        Payment existing = payments.findById(id).orElse(null);
        if (existing == null) {
            try {
                existing = tx.execute(status -> {
                    Payment created = new Payment(id, merchantId, request.amountCents(), request.currency(),
                            request.channel(), request.capturesAutomatically(), request.cardMasked(), fp,
                            clock.instant());
                    Payment saved = payments.saveAndFlush(created);
                    publish(saved); // le commerçant voit le paiement dès sa création
                    return saved;
                });
            } catch (DataIntegrityViolationException race) {
                // Deux demandes identiques en même temps : l'autre a gagné, on reprend son paiement.
                existing = payments.findById(id).orElseThrow();
            }
        }
        if (!existing.getMerchantId().equals(merchantId) || !existing.getFingerprint().equals(fp)) {
            throw Errors.idempotencyConflict();
        }
        // Nouveau paiement, ou demande rejouée alors que le réseau n'a jamais répondu : on (re)demande l'autorisation.
        // Le switch est idempotent : la même demande ne débite jamais deux fois.
        if (existing.getStatus() == PaymentStatus.EN_ATTENTE && !existing.isOtpRequired()) {
            authorize(existing, request);
        }
        return PaymentView.from(payments.findById(id).orElseThrow());
    }

    private void authorize(Payment payment, CreatePaymentRequest request) {
        SwitchResult result;
        try {
            result = network.authorize(new SwitchClient.Authorization(payment.getId(), payment.getMerchantId(),
                    props.merchantCountry(), payment.getAmountCents(), payment.getCurrency(), payment.getChannel(),
                    request.card(), request.walletToken(), clock.instant()));
        } catch (SwitchUnavailableException e) {
            noteAttempt(payment.getId());
            return; // reste EN_ATTENTE : jamais accepté par défaut
        } catch (SwitchRejectedException e) {
            throw rejected(e);
        }
        applyResult(payment.getId(), result);
        afterAuthorization(payment.getId());
    }

    // ------------------------------------------------------------------ OTP

    public PaymentView submitOtp(UUID merchantId, UUID id, String otp) {
        MDC.put("transactionId", id.toString());
        Payment p = owned(merchantId, id);
        if (p.getStatus() != PaymentStatus.EN_ATTENTE || !p.isOtpRequired()) {
            if (p.getStatus() == PaymentStatus.EN_ATTENTE) {
                throw Errors.invalidTransition("Ce paiement n'attend pas de code OTP");
            }
            return PaymentView.from(p); // déjà tranché : même réponse, idempotent
        }
        try {
            applyResult(id, network.otp(id, otp));
        } catch (SwitchUnavailableException e) {
            throw Errors.switchUnavailable();
        } catch (SwitchRejectedException e) {
            throw rejected(e);
        }
        afterAuthorization(id);
        return PaymentView.from(payments.findById(id).orElseThrow());
    }

    // ------------------------------------------------------------------ lecture

    public PaymentView get(UUID merchantId, UUID id) {
        return PaymentView.from(owned(merchantId, id));
    }

    // ------------------------------------------------------------------ capture, annulation

    /** Capture manuelle (autoCapture=false) ou reprise. Idempotente : un paiement déjà capturé répond la même chose. */
    public PaymentView capture(UUID merchantId, UUID id) {
        MDC.put("transactionId", id.toString());
        Payment p = owned(merchantId, id);
        if (p.getStatus() == PaymentStatus.CAPTUREE || p.getStatus() == PaymentStatus.REMBOURSEE) {
            return PaymentView.from(p);
        }
        if (p.getStatus() != PaymentStatus.AUTORISEE) {
            throw Errors.invalidTransition("Seul un paiement autorisé peut être capturé");
        }
        try {
            applyResult(id, network.capture(id, p.getAmountCents()));
        } catch (SwitchUnavailableException e) {
            throw Errors.switchUnavailable();
        } catch (SwitchRejectedException e) {
            throw rejected(e);
        }
        return PaymentView.from(payments.findById(id).orElseThrow());
    }

    public PaymentView cancel(UUID merchantId, UUID id, String reason) {
        MDC.put("transactionId", id.toString());
        Payment p = owned(merchantId, id);
        if (p.getStatus() == PaymentStatus.ANNULEE) {
            return PaymentView.from(p);
        }
        if (p.getStatus() == PaymentStatus.CAPTUREE || p.getStatus() == PaymentStatus.REMBOURSEE) {
            throw Errors.invalidTransition("Un paiement capturé ne s'annule pas : il se rembourse");
        }
        if (p.getStatus() == PaymentStatus.REFUSEE) {
            throw Errors.invalidTransition("Un paiement refusé n'a rien à annuler");
        }
        try {
            applyResult(id, network.cancel(id, reason));
        } catch (SwitchUnavailableException e) {
            throw Errors.switchUnavailable();
        } catch (SwitchRejectedException e) {
            throw rejected(e);
        }
        return PaymentView.from(payments.findById(id).orElseThrow());
    }

    // ------------------------------------------------------------------ remboursement

    /**
     * Remboursement total ou partiel. Le cumul ne dépasse jamais le montant capturé : la vérification et la création
     * se font sous verrou, et un remboursement en attente compte déjà. Rejouer le même refundId est sans effet.
     */
    public RefundView refund(UUID merchantId, UUID id, UUID refundId, long amountCents) {
        MDC.put("transactionId", id.toString());
        owned(merchantId, id);
        UUID rid = refundId != null ? refundId : UUID.randomUUID();
        Refund refund = tx.execute(status -> {
            Payment p = payments.lockById(id).orElseThrow(Errors::paymentNotFound);
            Refund known = refunds.findById(rid).orElse(null);
            if (known != null) {
                if (!known.getPaymentId().equals(id) || known.getAmountCents() != amountCents) {
                    throw Errors.idempotencyConflict();
                }
                return known;
            }
            if (p.getStatus() != PaymentStatus.CAPTUREE) {
                throw Errors.invalidTransition("Seul un paiement capturé peut être remboursé");
            }
            if (refunds.sumActive(id) + amountCents > p.getAmountCents()) {
                throw Errors.refundExceedsCaptured();
            }
            return refunds.save(new Refund(rid, id, amountCents, clock.instant()));
        });
        if (refund.getStatus() == RefundStatus.PENDING) {
            sendRefund(refund);
        }
        return RefundView.from(refunds.findById(rid).orElseThrow());
    }

    /** Envoie (ou renvoie) un remboursement au switch. Appelé aussi par la reprise automatique. */
    void sendRefund(Refund refund) {
        SwitchRefundResult result;
        try {
            result = network.refund(refund.getId(), refund.getPaymentId(), refund.getAmountCents());
        } catch (SwitchUnavailableException e) {
            tx.executeWithoutResult(s -> refunds.findById(refund.getId()).ifPresent(r -> {
                r.countAttempt(clock.instant());
                refunds.save(r);
            }));
            return; // reste PENDING : la reprise le renverra avec le MÊME refundId
        } catch (SwitchRejectedException e) {
            log.info("Remboursement {} refusé par le réseau : {}", refund.getId(), e.getCode());
            tx.executeWithoutResult(s -> refunds.findById(refund.getId()).ifPresent(r -> {
                r.failed(clock.instant());
                refunds.save(r);
            }));
            return;
        }
        tx.executeWithoutResult(s -> {
            Refund r = refunds.findById(refund.getId()).orElseThrow();
            if (r.getStatus() != RefundStatus.PENDING) {
                return;
            }
            Instant now = clock.instant();
            if ("DONE".equals(result.state())) {
                Payment p = payments.lockById(r.getPaymentId()).orElseThrow();
                r.done(now);
                p.recordRefund(r.getAmountCents(), now);
                refunds.save(r);
                publish(p);
            } else if ("FAILED".equals(result.state())) {
                r.failed(now);
                refunds.save(r);
            }
        });
    }

    // ------------------------------------------------------------------ reprises (appelées par RetryJob)

    /** Redemande au switch où en est un paiement resté sans réponse. */
    void refreshPending(UUID id) {
        try {
            applyResult(id, network.status(id));
            afterAuthorization(id);
        } catch (SwitchUnavailableException e) {
            noteAttempt(id);
        } catch (SwitchRejectedException e) {
            if ("TRANSACTION_NOT_FOUND".equals(e.getCode())) {
                // Le réseau n'a jamais reçu la demande : rien n'a été débité, on peut refuser sans risque.
                refuseNeverReceived(id);
            } else {
                noteAttempt(id);
            }
        }
    }

    void retryCapture(UUID id) {
        Payment p = payments.findById(id).orElse(null);
        if (p == null || p.getStatus() != PaymentStatus.AUTORISEE || !p.isAutoCapture()) {
            return;
        }
        try {
            applyResult(id, network.capture(id, p.getAmountCents()));
        } catch (SwitchUnavailableException e) {
            noteAttempt(id);
        } catch (SwitchRejectedException e) {
            log.warn("Capture {} refusée par le réseau : {}", id, e.getCode());
            noteAttempt(id);
        }
    }

    // ------------------------------------------------------------------ interne

    /** Après une autorisation réussie : capture automatique si demandée. Un échec laisse AUTORISEE (la reprise réessaiera). */
    private void afterAuthorization(UUID id) {
        Payment p = payments.findById(id).orElseThrow();
        if (p.getStatus() == PaymentStatus.AUTORISEE && p.isAutoCapture()) {
            try {
                applyResult(id, network.capture(id, p.getAmountCents()));
            } catch (SwitchUnavailableException | SwitchRejectedException e) {
                log.info("Capture automatique différée pour {}", id);
                noteAttempt(id);
            }
        }
    }

    private void applyResult(UUID id, SwitchResult r) {
        tx.executeWithoutResult(s -> {
            Payment p = payments.lockById(id).orElseThrow(Errors::paymentNotFound);
            PaymentStatus status = PaymentStatus.valueOf(r.status());
            if (p.apply(status, r.declineCode(), r.otpRequired(), r.authorizationCode(), clock.instant())) {
                payments.save(p);
                publish(p);
            }
        });
    }

    private void refuseNeverReceived(UUID id) {
        tx.executeWithoutResult(s -> {
            Payment p = payments.lockById(id).orElseThrow();
            if (p.apply(PaymentStatus.REFUSEE, "BANQUE_INDISPONIBLE", false, null, clock.instant())) {
                payments.save(p);
                publish(p);
            }
        });
    }

    private void noteAttempt(UUID id) {
        tx.executeWithoutResult(s -> payments.findById(id).ifPresent(p -> {
            p.countAttempt(clock.instant());
            payments.save(p);
        }));
    }

    /** À appeler dans une transaction : l'événement est écrit avec le changement, ou pas du tout. */
    private void publish(Payment p) {
        try {
            outbox.save(new OutboxEvent(mapper.writeValueAsString(PaymentEvent.from(p)), clock.instant()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Événement non sérialisable", e);
        }
    }

    private Payment owned(UUID merchantId, UUID id) {
        Payment p = payments.findById(id).orElseThrow(Errors::paymentNotFound);
        if (!p.getMerchantId().equals(merchantId)) {
            throw Errors.paymentNotFound(); // même réponse qu'un paiement inexistant
        }
        return p;
    }

    private static ApiException rejected(SwitchRejectedException e) {
        HttpStatus status = "IDEMPOTENCY_CONFLICT".equals(e.getCode()) || e.getCode().startsWith("INVALID")
                || e.getCode().endsWith("REJECTED") || e.getCode().startsWith("REFUND") ? HttpStatus.CONFLICT
                : HttpStatus.BAD_REQUEST;
        return new ApiException(e.getCode(), status, e.getMessage());
    }

}
