package com.auction.notification.events;

import java.math.BigDecimal;
import java.time.Instant;

/** Topic bid.placed, published by bidding-service. */
public record BidPlaced(Long auctionId, Long bidderId, BigDecimal amount, Instant timestamp) {
}
