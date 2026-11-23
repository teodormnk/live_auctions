CREATE TABLE bids (
    id          BIGSERIAL PRIMARY KEY,
    auction_id  BIGINT NOT NULL,
    bidder_id   BIGINT NOT NULL,
    amount      NUMERIC(12,2) NOT NULL,
    placed_at   TIMESTAMPTZ NOT NULL,
    status      VARCHAR(20) NOT NULL,
    CONSTRAINT chk_bids_amount CHECK (amount > 0),
    CONSTRAINT chk_bids_status CHECK (status IN ('HIGHEST', 'OUTBID'))
);

CREATE INDEX idx_bids_auction_amount
    ON bids (auction_id, amount DESC, placed_at ASC);

CREATE TABLE auction_state (
    auction_id      BIGINT PRIMARY KEY,
    highest_bid_id  BIGINT,
    highest_amount  NUMERIC(12,2),
    version         BIGINT NOT NULL DEFAULT 0,
    ended           BOOLEAN NOT NULL DEFAULT FALSE
);
