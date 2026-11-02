package com.auction.listing.bidding;

import java.util.Optional;

import org.springframework.stereotype.Component;

/**
 * Placeholder until bidding-service exists: reports that nobody bid, so every auction
 * ends with NO_WINNER. Will be replaced by a Feign client.
 */
@Component
public class StubBiddingClient implements BiddingClient {

    @Override
    public Optional<HighestBid> findHighestBid(Long auctionId) {
        return Optional.empty();
    }
}
