package com.auction.notification.events;

import java.math.BigDecimal;

/** Topic bidder.outbid, published by bidding-service. bidderId is the bidder who lost the lead. */
public record BidderOutbid(Long auctionId, Long bidderId, Long newBidderId, BigDecimal newAmount) {
}
