CREATE TABLE auctions (
    id            BIGSERIAL     PRIMARY KEY,
    seller_id     BIGINT        NOT NULL,
    title         VARCHAR(200)  NOT NULL,
    description   VARCHAR(2000),
    start_price   NUMERIC(12,2) NOT NULL,
    reserve_price NUMERIC(12,2) NOT NULL,
    min_increment NUMERIC(12,2) NOT NULL,
    start_time    TIMESTAMPTZ   NOT NULL,
    end_time      TIMESTAMPTZ   NOT NULL,
    status        VARCHAR(20)   NOT NULL,
    current_price NUMERIC(12,2) NOT NULL,
    winner_id     BIGINT,
    version       BIGINT        NOT NULL DEFAULT 0,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT now(),

    -- Same rules as the API validation, as a last line of defence
    CONSTRAINT chk_auctions_prices   CHECK (start_price > 0 AND min_increment > 0 AND reserve_price >= start_price),
    CONSTRAINT chk_auctions_times    CHECK (end_time > start_time),
    CONSTRAINT chk_auctions_status   CHECK (status IN ('SCHEDULED', 'ACTIVE', 'ENDED', 'CANCELLED'))
);

-- The scheduler looks up auctions by status and due time every second
CREATE INDEX idx_auctions_status_start_time ON auctions (status, start_time);
CREATE INDEX idx_auctions_status_end_time   ON auctions (status, end_time);
