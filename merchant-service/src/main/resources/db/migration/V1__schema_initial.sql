-- Copie de lecture alimentée par les événements payment.status-changed d'acquirer-service.
-- Aucune lecture de la base de l'acquéreur : on ne partage jamais une base entre services.
CREATE TABLE merchant_transactions (
    transaction_id UUID PRIMARY KEY,
    merchant_id    UUID         NOT NULL,
    status         VARCHAR(12)  NOT NULL,
    decline_code   VARCHAR(30),
    amount_cents   BIGINT       NOT NULL,
    refunded_cents BIGINT       NOT NULL DEFAULT 0,
    currency       CHAR(3)      NOT NULL,
    channel        VARCHAR(10)  NOT NULL,
    card_masked    VARCHAR(20)  NOT NULL,
    revision       BIGINT       NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_mt_merchant_date ON merchant_transactions (merchant_id, created_at);
