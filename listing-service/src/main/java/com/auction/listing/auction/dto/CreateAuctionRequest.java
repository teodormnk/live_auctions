package com.auction.listing.auction.dto;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Field-level checks only; rules that compare fields live in AuctionValidator. */
public record CreateAuctionRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 2000) String description,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal startPrice,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal reservePrice,
        @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal minIncrement,
        @NotNull Instant startTime,
        @NotNull Instant endTime) {
}
