package com.auction.notification.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record BidPlacedEvent(Long auctionId, Long bidderId, BigDecimal amount, Instant timestamp) {
}
