package com.auction.bidding.events;

public interface BiddingEventPublisher {
    void publish(BidPlaced event);

    void publish(BidderOutbid event);
}
