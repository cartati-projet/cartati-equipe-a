CREATE TABLE payments (
    id                 UUID PRIMARY KEY,           -- = transactionId, généré par l'acquéreur
    merchant_id        UUID         NOT NULL,
    amount_cents       BIGINT       NOT NULL CHECK (amount_cents > 0),
    currency           CHAR(3)      NOT NULL,
    channel            VARCHAR(10)  NOT NULL,
    status             VARCHAR(12)  NOT NULL,
    decline_code       VARCHAR(30),
    authorization_code VARCHAR(30),
    otp_required       BOOLEAN      NOT NULL DEFAULT FALSE,
    auto_capture       BOOLEAN      NOT NULL DEFAULT TRUE,
    card_masked        VARCHAR(20)  NOT NULL,       -- 6 premiers + ****** + 4 derniers. Jamais le numéro complet.
    fingerprint        VARCHAR(64)  NOT NULL,       -- empreinte de la demande (idempotence)
    refunded_cents     BIGINT       NOT NULL DEFAULT 0,
    attempts           INTEGER      NOT NULL DEFAULT 0,
    revision           BIGINT       NOT NULL DEFAULT 0, -- compteur d'événements publiés
    created_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    version            BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_payments_merchant ON payments (merchant_id, created_at);
CREATE INDEX idx_payments_status ON payments (status, updated_at);

CREATE TABLE refunds (
    id           UUID PRIMARY KEY,
    payment_id   UUID        NOT NULL REFERENCES payments (id),
    amount_cents BIGINT      NOT NULL CHECK (amount_cents > 0),
    status       VARCHAR(10) NOT NULL,              -- PENDING, DONE, FAILED
    attempts     INTEGER     NOT NULL DEFAULT 0,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    version      BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_refunds_payment ON refunds (payment_id);

-- Événements à publier : écrits dans la même transaction que le changement de statut (rien n'est perdu
-- si RabbitMQ est arrêté), publiés ensuite au moins une fois ; merchant-service dédoublonne.
CREATE TABLE outbox (
    id           BIGSERIAL PRIMARY KEY,
    payload      TEXT        NOT NULL,
    created_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    published_at TIMESTAMP WITH TIME ZONE
);
CREATE INDEX idx_outbox_unpublished ON outbox (published_at);
