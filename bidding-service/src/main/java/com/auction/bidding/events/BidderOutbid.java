package com.auction.bidding.events;

import java.math.BigDecimal;

public record BidderOutbid(Long auctionId, Long bidderId, Long newBidderId, BigDecimal newAmount) {
}
