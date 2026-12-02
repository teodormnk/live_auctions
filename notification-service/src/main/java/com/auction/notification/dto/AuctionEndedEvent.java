package com.auction.notification.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record AuctionEndedEvent (
        Long auctionId,
        Long sellerId,
        String title,
        String outcome,
        Long winnerId,
        BigDecimal finalPrice,
        Instant timestamp
) {}