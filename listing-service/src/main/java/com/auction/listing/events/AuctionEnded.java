package com.auction.listing.events;

import java.math.BigDecimal;
import java.time.Instant;

import com.auction.listing.auction.AuctionOutcome;

/** winnerId and finalPrice are null when outcome is NO_WINNER. */
public record AuctionEnded(
        Long auctionId,
        Long sellerId,
        String title,
        AuctionOutcome outcome,
        Long winnerId,
        BigDecimal finalPrice,
        Instant timestamp) {
}
