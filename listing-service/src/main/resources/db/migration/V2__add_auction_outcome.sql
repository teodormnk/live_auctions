-- How an ENDED auction finished; NULL while it is scheduled, active or cancelled
ALTER TABLE auctions ADD COLUMN outcome VARCHAR(20);

ALTER TABLE auctions ADD CONSTRAINT chk_auctions_outcome
    CHECK (outcome IN ('SOLD', 'NO_WINNER'));
