package com.auction.notification.events;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Topic auction.ended, published by listing-service.
 * outcome is "SOLD" or "NO_WINNER"; winnerId and finalPrice are null for NO_WINNER.
 */
public record AuctionEnded(Long auctionId, Long sellerId, String title, String outcome, Long winnerId,
                           BigDecimal finalPrice, Instant timestamp) {

    public static final String SOLD = "SOLD";

    public boolean sold() {
        return SOLD.equals(outcome) && winnerId != null;
    }
}
