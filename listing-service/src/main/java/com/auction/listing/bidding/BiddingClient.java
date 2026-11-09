package com.auction.listing.bidding;

import java.util.Optional;

/** What listing-service needs from bidding-service. */
public interface BiddingClient {

    /** The highest valid bid for the auction, or empty if nobody bid. */
    Optional<HighestBid> findHighestBid(Long auctionId);
}
