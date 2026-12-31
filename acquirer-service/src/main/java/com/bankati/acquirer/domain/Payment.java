package com.bankati.acquirer.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Un paiement vu par l'acquéreur. Règle clé : jamais AUTORISEE par défaut. Une absence de réponse laisse EN_ATTENTE.
 * Aucun numéro complet, CVV ou OTP n'est jamais stocké ici.
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    private UUID id;
    @Column(name = "merchant_id", nullable = false)
    private UUID merchantId;
    @Column(name = "amount_cents", nullable = false)
    private long amountCents;
    @Column(nullable = false, length = 3)
    private String currency;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Channel channel;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private PaymentStatus status;
    @Column(name = "decline_code", length = 30)
    private String declineCode;
    @Column(name = "authorization_code", length = 30)
    private String authorizationCode;
    @Column(name = "otp_required", nullable = false)
    private boolean otpRequired;
    @Column(name = "auto_capture", nullable = false)
    private boolean autoCapture;
    @Column(name = "card_masked", nullable = false, length = 20)
    private String cardMasked;
    @Column(nullable = false, length = 64)
    private String fingerprint;
    @Column(name = "refunded_cents", nullable = false)
    private long refundedCents;
    @Column(nullable = false)
    private int attempts;
    @Column(nullable = false)
    private long revision;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    // Wrapper Long : une clé assignée à la main ne doit pas faire croire à Hibernate que l'entité existe déjà.
    @Version
    private Long version;

    protected Payment() {
    }

    public Payment(UUID id, UUID merchantId, long amountCents, String currency, Channel channel, boolean autoCapture,
                   String cardMasked, String fingerprint, Instant now) {
        this.id = id;
        this.merchantId = merchantId;
        this.amountCents = amountCents;
        this.currency = currency;
        this.channel = channel;
        this.autoCapture = autoCapture;
        this.cardMasked = cardMasked;
        this.fingerprint = fingerprint;
        this.status = PaymentStatus.EN_ATTENTE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Applique la réponse du réseau. Retourne true si quelque chose a changé (donc s'il faut publier). */
    public boolean apply(PaymentStatus newStatus, String newDecline, boolean newOtpRequired, String authCode, Instant now) {
        if (!canMoveTo(newStatus)) {
            // Une réponse en retard ou rejouée ne doit jamais faire reculer un paiement.
            return false;
        }
        boolean changed = status != newStatus || otpRequired != newOtpRequired
                || !java.util.Objects.equals(declineCode, newDecline)
                || !java.util.Objects.equals(authorizationCode, authCode);
        if (!changed) {
            return false;
        }
        this.status = newStatus;
        this.declineCode = newDecline;
        this.otpRequired = newOtpRequired;
        this.authorizationCode = authCode == null ? this.authorizationCode : authCode;
        this.updatedAt = now;
        this.revision++;
        return true;
    }

    private boolean canMoveTo(PaymentStatus next) {
        if (next == status) {
            return true;
        }
        return switch (status) {
            case EN_ATTENTE -> next == PaymentStatus.AUTORISEE || next == PaymentStatus.REFUSEE
                    || next == PaymentStatus.ANNULEE || next == PaymentStatus.CAPTUREE;
            case AUTORISEE -> next == PaymentStatus.CAPTUREE || next == PaymentStatus.ANNULEE;
            case CAPTUREE -> next == PaymentStatus.REMBOURSEE;
            case REFUSEE, ANNULEE, REMBOURSEE -> false;
        };
    }

    public void recordRefund(long amountCents, Instant now) {
        this.refundedCents += amountCents;
        if (refundedCents >= this.amountCents) {
            this.status = PaymentStatus.REMBOURSEE;
        }
        this.updatedAt = now;
        this.revision++;
    }

    public void countAttempt(Instant now) {
        this.attempts++;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getMerchantId() { return merchantId; }
    public long getAmountCents() { return amountCents; }
    public String getCurrency() { return currency; }
    public Channel getChannel() { return channel; }
    public PaymentStatus getStatus() { return status; }
    public String getDeclineCode() { return declineCode; }
    public String getAuthorizationCode() { return authorizationCode; }
    public boolean isOtpRequired() { return otpRequired; }
    public boolean isAutoCapture() { return autoCapture; }
    public String getCardMasked() { return cardMasked; }
    public String getFingerprint() { return fingerprint; }
    public long getRefundedCents() { return refundedCents; }
    public int getAttempts() { return attempts; }
    public long getRevision() { return revision; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
