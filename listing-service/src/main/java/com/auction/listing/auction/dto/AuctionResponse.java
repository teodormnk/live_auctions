package com.auction.listing.auction.dto;

import java.math.BigDecimal;
import java.time.Instant;

import com.auction.listing.auction.Auction;
import com.auction.listing.auction.AuctionOutcome;
import com.auction.listing.auction.AuctionStatus;

public record AuctionResponse(
        Long id,
        Long sellerId,
        String title,
        String description,
        BigDecimal startPrice,
        BigDecimal reservePrice,
        BigDecimal minIncrement,
        Instant startTime,
        Instant endTime,
        AuctionStatus status,
        BigDecimal currentPrice,
        Long winnerId,
        AuctionOutcome outcome,
        Instant createdAt) {

    public static AuctionResponse from(Auction a) {
        return new AuctionResponse(
                a.getId(),
                a.getSellerId(),
                a.getTitle(),
                a.getDescription(),
                a.getStartPrice(),
                a.getReservePrice(),
                a.getMinIncrement(),
                a.getStartTime(),
                a.getEndTime(),
                a.getStatus(),
                a.getCurrentPrice(),
                a.getWinnerId(),
                a.getOutcome(),
                a.getCreatedAt());
    }
}
