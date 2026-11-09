package com.auction.listing.events;

/**
 * Sends lifecycle events to the other services. The implementation is picked with
 * listing.events.publisher: "log" (default, no broker needed) or "rabbit".
 * Implementations must not throw: the auction is already updated in the database
 * when an event is published, so a failure is logged instead of undoing the transition.
 */
public interface AuctionEventPublisher {

    void publish(AuctionActivated event);

    void publish(AuctionEnded event);
}
