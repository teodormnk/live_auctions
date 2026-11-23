package com.auction.notification.dto;

import java.math.BigDecimal;

public record BidderOutbidEvent(Long auctionId, Long bidderId, Long newBidderId, BigDecimal newAmount) {
}
