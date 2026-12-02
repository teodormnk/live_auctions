package com.auction.bidding.events;

import java.math.BigDecimal;
import java.time.Instant;

public record AuctionEnded(
        Long auctionId,
        Long sellerId,
        String title,
        String outcome,
        Long winnerId,
        BigDecimal finalPrice,
        Instant timestamp) {
}
