package com.auction.bidding.events;

import java.math.BigDecimal;

public record AuctionEnded(Long auctionId, Long sellerId, String title,
                           String outcome, Long winnerId, BigDecimal finalPrice) {
}
