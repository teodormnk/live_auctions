package com.auction.bidding.events;

import java.math.BigDecimal;
import java.time.Instant;

public record BidPlaced(Long auctionId, Long bidderId, BigDecimal amount, Instant timestamp) {
}
