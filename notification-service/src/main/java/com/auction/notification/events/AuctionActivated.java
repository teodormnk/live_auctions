package com.auction.notification.events;

import java.math.BigDecimal;
import java.time.Instant;

/** Topic auction.activated, published by listing-service. */
public record AuctionActivated(Long auctionId, Long sellerId, String title, BigDecimal startPrice, Instant endTime,
                               Instant timestamp) {
}
