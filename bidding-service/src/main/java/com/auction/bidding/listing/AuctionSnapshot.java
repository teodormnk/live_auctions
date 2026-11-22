package com.auction.bidding.listing;

import java.math.BigDecimal;
import java.time.Instant;

public record AuctionSnapshot(
        Long id,
        Long sellerId,
        String status,
        BigDecimal startPrice,
        BigDecimal reservePrice,
        BigDecimal minIncrement,
        Instant startTime,
        Instant endTime,
        BigDecimal currentPrice) {
}
