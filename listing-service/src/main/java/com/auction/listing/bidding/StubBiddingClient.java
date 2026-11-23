package com.auction.listing.bidding;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Used while bidding-service doesn't serve GetHighestBid yet (listing.bidding.client=stub):
 * reports that nobody bid, so every auction ends with NO_WINNER.
 */
@Component
@ConditionalOnProperty(name = "listing.bidding.client", havingValue = "stub", matchIfMissing = true)
public class StubBiddingClient implements BiddingClient {

    @Override
    public Optional<HighestBid> findHighestBid(Long auctionId) {
        return Optional.empty();
    }
}
