package com.auction.bidding.bid.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PlaceBidRequest(
        @NotNull Long auctionId,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal amount) {
}
