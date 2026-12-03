CREATE TABLE payments (
    id              UUID          PRIMARY KEY,
    -- One payment per auction: a redelivered auction.ended event can't create a second one
    auction_id      BIGINT        NOT NULL UNIQUE,
    payer_id        BIGINT        NOT NULL,
    seller_id       BIGINT        NOT NULL,
    amount          NUMERIC(12,2) NOT NULL,
    currency        VARCHAR(3)    NOT NULL,
    status          VARCHAR(16)   NOT NULL,
    -- STRIPE or SIMULATED; provider_ref is the Stripe PaymentIntent id (pi_...) or a simulated id
    provider        VARCHAR(16)   NOT NULL,
    provider_ref    VARCHAR(255)  UNIQUE,
    failure_reason  TEXT,
    created_at      TIMESTAMPTZ   NOT NULL,
    updated_at      TIMESTAMPTZ   NOT NULL,
    version         BIGINT        NOT NULL DEFAULT 0
);

CREATE INDEX idx_payments_payer ON payments (payer_id, created_at DESC);
CREATE INDEX idx_payments_seller ON payments (seller_id, created_at DESC);
