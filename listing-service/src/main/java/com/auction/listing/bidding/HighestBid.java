package com.auction.listing.bidding;

import java.math.BigDecimal;

public record HighestBid(Long bidderId, BigDecimal amount) {
}
