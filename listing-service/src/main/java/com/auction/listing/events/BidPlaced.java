package com.auction.listing.events;

import java.math.BigDecimal;
import java.time.Instant;

/** Published by bidding-service on topic bid.placed; read by BidPlacedListener. */
public record BidPlaced(Long auctionId, Long bidderId, BigDecimal amount, Instant timestamp) {
}
