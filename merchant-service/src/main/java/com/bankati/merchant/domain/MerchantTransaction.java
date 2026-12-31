package com.bankati.merchant.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Ce que le commerçant voit d'une transaction. Aucune donnée sensible : le numéro est toujours masqué. */
@Entity
@Table(name = "merchant_transactions")
public class MerchantTransaction {

    @Id
    @Column(name = "transaction_id")
    private UUID transactionId;
    @Column(name = "merchant_id", nullable = false)
    private UUID merchantId;
    @Column(nullable = false, length = 12)
    private String status;
    @Column(name = "decline_code", length = 30)
    private String declineCode;
    @Column(name = "amount_cents", nullable = false)
    private long amountCents;
    @Column(name = "refunded_cents", nullable = false)
    private long refundedCents;
    @Column(nullable = false, length = 3)
    private String currency;
    @Column(nullable = false, length = 10)
    private String channel;
    @Column(name = "card_masked", nullable = false, length = 20)
    private String cardMasked;
    @Column(nullable = false)
    private long revision;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
    @Version
    private Long version;

    protected MerchantTransaction() {
    }

    public MerchantTransaction(UUID transactionId) {
        this.transactionId = transactionId;
    }

    /** Applique un événement. Un événement plus ancien que ce qu'on connaît (rejoué, en retard) est ignoré. */
    public boolean apply(PaymentEvent e) {
        // « revision » augmente à chaque changement chez l'acquéreur : égal ou plus petit = déjà vu ou en retard.
        if (this.createdAt != null && e.revision() <= this.revision) {
            return false;
        }
        this.merchantId = e.merchantId();
        this.status = e.status();
        this.declineCode = e.declineCode();
        this.amountCents = e.amountCents();
        this.refundedCents = e.refundedCents();
        this.currency = e.currency();
        this.channel = e.channel();
        this.cardMasked = e.cardMasked();
        this.revision = e.revision();
        this.createdAt = e.createdAt();
        this.updatedAt = e.updatedAt();
        return true;
    }

    public UUID getTransactionId() { return transactionId; }
    public UUID getMerchantId() { return merchantId; }
    public String getStatus() { return status; }
    public String getDeclineCode() { return declineCode; }
    public long getAmountCents() { return amountCents; }
    public long getRefundedCents() { return refundedCents; }
    public String getCurrency() { return currency; }
    public String getChannel() { return channel; }
    public String getCardMasked() { return cardMasked; }
    public long getRevision() { return revision; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
