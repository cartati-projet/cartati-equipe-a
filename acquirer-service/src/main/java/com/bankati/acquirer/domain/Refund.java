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

/** Un remboursement total ou partiel. Son identifiant sert de clé d'idempotence jusqu'à l'émetteur. */
@Entity
@Table(name = "refunds")
public class Refund {

    @Id
    private UUID id;
    @Column(name = "payment_id", nullable = false)
    private UUID paymentId;
    @Column(name = "amount_cents", nullable = false)
    private long amountCents;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RefundStatus status;
    @Column(nullable = false)
    private int attempts;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Version
    private Long version;

    protected Refund() {
    }

    public Refund(UUID id, UUID paymentId, long amountCents, Instant now) {
        this.id = id;
        this.paymentId = paymentId;
        this.amountCents = amountCents;
        this.status = RefundStatus.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void done(Instant now) {
        this.status = RefundStatus.DONE;
        this.updatedAt = now;
    }

    public void failed(Instant now) {
        this.status = RefundStatus.FAILED;
        this.updatedAt = now;
    }

    public void countAttempt(Instant now) {
        this.attempts++;
        this.updatedAt = now;
    }

    public UUID getId() { return id; }
    public UUID getPaymentId() { return paymentId; }
    public long getAmountCents() { return amountCents; }
    public RefundStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public Instant getCreatedAt() { return createdAt; }
}
