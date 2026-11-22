package com.auction.bidding.bid.dto;

import java.math.BigDecimal;

public record HighestBidResponse(Long bidderId, BigDecimal amount) {
}
