package com.auction.listing.auction;

import java.time.Clock;
import java.time.Instant;

import org.springframework.stereotype.Service;

import com.auction.listing.bidding.BiddingClient;
import com.auction.listing.bidding.HighestBid;
import com.auction.listing.events.AuctionActivated;
import com.auction.listing.events.AuctionEnded;
import com.auction.listing.events.AuctionEventPublisher;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Moves auctions through SCHEDULED -> ACTIVE -> ENDED when their time comes.
 * Every transition is a conditional UPDATE, so if two scheduler runs (or two instances)
 * see the same auction, only the one whose UPDATE changes a row performs the transition.
 * No surrounding transaction: each UPDATE commits on its own, so one failing auction
 * doesn't roll back the others.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuctionLifecycleService {

    private final AuctionRepository repository;
    private final BiddingClient biddingClient;
    private final AuctionEventPublisher eventPublisher;
    private final Clock clock;

    /** Returns how many auctions this call activated. */
    public int activateDueAuctions() {
        Instant now = clock.instant();
        int activated = 0;
        for (Auction auction : repository.findByStatusAndStartTimeLessThanEqual(AuctionStatus.SCHEDULED, now)) {
            if (repository.updateStatus(auction.getId(), AuctionStatus.SCHEDULED, AuctionStatus.ACTIVE) == 1) {
                log.info("Auction {} is now ACTIVE", auction.getId());
                eventPublisher.publish(new AuctionActivated(auction.getId(), auction.getSellerId(),
                        auction.getTitle(), auction.getStartPrice(), auction.getEndTime(), clock.instant()));
                activated++;
            }
        }
        return activated;
    }

    /** Returns how many auctions this call closed. */
    public int closeDueAuctions() {
        Instant now = clock.instant();
        int closed = 0;
        for (Auction auction : repository.findByStatusAndEndTimeLessThanEqual(AuctionStatus.ACTIVE, now)) {
            try {
                if (close(auction)) {
                    closed++;
                }
            } catch (RuntimeException e) {
                // e.g. bidding-service is down: the auction stays ACTIVE and is retried on the next run
                log.warn("Could not close auction {}, will retry", auction.getId(), e);
            }
        }
        return closed;
    }

    /*
     * The highest bid is read before the UPDATE (the README diagram shows the opposite order).
     * This way, if bidding-service fails, the auction simply stays ACTIVE instead of being
     * ENDED without a result. No new bids can arrive meanwhile, because bidding-service
     * rejects bids once now >= endTime.
     */
    private boolean close(Auction auction) {
        HighestBid winner = biddingClient.findHighestBid(auction.getId())
                .filter(bid -> bid.amount().compareTo(auction.getReservePrice()) >= 0)
                .orElse(null);

        int updated = winner != null
                ? repository.closeIfActive(auction.getId(), AuctionOutcome.SOLD, winner.bidderId(), winner.amount())
                : repository.closeIfActive(auction.getId(), AuctionOutcome.NO_WINNER, null, auction.getCurrentPrice());
        if (updated == 0) {
            return false;
        }

        AuctionEnded event;
        if (winner != null) {
            log.info("Auction {} ENDED: SOLD to {} for {}", auction.getId(), winner.bidderId(), winner.amount());
            event = new AuctionEnded(auction.getId(), auction.getSellerId(), auction.getTitle(),
                    AuctionOutcome.SOLD, winner.bidderId(), winner.amount(), clock.instant());
        } else {
            log.info("Auction {} ENDED: NO_WINNER", auction.getId());
            event = new AuctionEnded(auction.getId(), auction.getSellerId(), auction.getTitle(),
                    AuctionOutcome.NO_WINNER, null, null, clock.instant());
        }
        // Only the run whose UPDATE closed the auction gets here, so the event is sent once
        eventPublisher.publish(event);
        return true;
    }
}
