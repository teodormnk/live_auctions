package com.auction.listing.auction;

import java.math.BigDecimal;
import java.time.Instant;

import com.auction.listing.auction.dto.CreateAuctionRequest;

/** Test data shared by the auction tests: start price 100.00, reserve price 150.00. */
final class AuctionFixtures {

    static final Long SELLER_ID = 7L;
    static final BigDecimal START_PRICE = new BigDecimal("100.00");
    static final BigDecimal RESERVE_PRICE = new BigDecimal("150.00");

    private AuctionFixtures() {
    }

    /** Pass id = null for an auction that will be saved to the database. */
    static Auction auction(Long id, AuctionStatus status, Instant startTime, Instant endTime) {
        Auction auction = new Auction();
        auction.setId(id);
        auction.setSellerId(SELLER_ID);
        auction.setTitle("Vintage watch");
        auction.setStartPrice(START_PRICE);
        auction.setReservePrice(RESERVE_PRICE);
        auction.setMinIncrement(new BigDecimal("5.00"));
        auction.setStartTime(startTime);
        auction.setEndTime(endTime);
        auction.setStatus(status);
        auction.setCurrentPrice(START_PRICE);
        auction.setCreatedAt(startTime.minusSeconds(3600));
        return auction;
    }

    static CreateAuctionRequest request(Instant startTime, Instant endTime,
                                        String startPrice, String reservePrice) {
        return new CreateAuctionRequest("Vintage watch", "Works fine",
                new BigDecimal(startPrice), new BigDecimal(reservePrice), new BigDecimal("5.00"),
                startTime, endTime);
    }
}
