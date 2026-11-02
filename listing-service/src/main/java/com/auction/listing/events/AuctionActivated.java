package com.auction.listing.events;

import java.math.BigDecimal;
import java.time.Instant;

public record AuctionActivated(
        Long auctionId,
        Long sellerId,
        String title,
        BigDecimal startPrice,
        Instant endTime,
        Instant timestamp) {
}
