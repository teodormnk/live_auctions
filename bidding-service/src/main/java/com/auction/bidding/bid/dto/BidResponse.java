package com.auction.bidding.bid.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.auction.bidding.bid.BidStatus;

public record BidResponse(
        Long id,
        Long auctionId,
        Long bidderId,
        BigDecimal amount,
        Instant placedAt,
        BidStatus status) {
}
