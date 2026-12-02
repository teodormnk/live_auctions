CREATE TABLE notifications (
    id          UUID         PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    type        VARCHAR(32)  NOT NULL,
    auction_id  BIGINT,
    message     TEXT         NOT NULL,
    is_read     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ  NOT NULL,
    -- Kafka delivers at least once: the same event must not create the same notification twice
    dedup_key   VARCHAR(255) NOT NULL UNIQUE
);

CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at DESC);
