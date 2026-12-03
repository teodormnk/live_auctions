package com.auction.listing.auction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface AuctionRepository extends JpaRepository<Auction, Long> {

    List<Auction> findAllByOrderByStartTimeAsc();

    List<Auction> findByStatusOrderByStartTimeAsc(AuctionStatus status);

    List<Auction> findByStatusAndStartTimeLessThanEqual(AuctionStatus status, Instant time);

    List<Auction> findByStatusAndEndTimeLessThanEqual(AuctionStatus status, Instant time);

    /**
     * Changes the status only if it is still {@code from}. Returns the number of updated rows:
     * 0 means someone else (another request or scheduler instance) changed it first.
     * {@code @Transactional} lets the scheduler call it on its own; inside a service
     * transaction it simply joins that one.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Auction a
               set a.status = :to, a.version = a.version + 1
             where a.id = :id and a.status = :from
            """)
    int updateStatus(Long id, AuctionStatus from, AuctionStatus to);

    /**
     * ACTIVE -> ENDED together with the result, in one statement, so a closed auction never
     * exists without its result. Returns 0 if the auction was no longer ACTIVE (already closed
     * by another scheduler instance, or cancelled by an admin).
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Auction a
               set a.status = com.auction.listing.auction.AuctionStatus.ENDED,
                   a.outcome = :outcome,
                   a.winnerId = :winnerId,
                   a.currentPrice = :finalPrice,
                   a.version = a.version + 1
             where a.id = :id and a.status = com.auction.listing.auction.AuctionStatus.ACTIVE
            """)
    int closeIfActive(Long id, AuctionOutcome outcome, Long winnerId, BigDecimal finalPrice);

    /**
     * Sets the current price to a new bid, but only upwards and only while the auction is ACTIVE.
     * Kafka can deliver a bid twice or an older, lower bid after a newer one; both then change
     * nothing (returns 0), so the price never goes down.
     */
    @Transactional
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Auction a
               set a.currentPrice = :amount, a.version = a.version + 1
             where a.id = :id
               and a.status = com.auction.listing.auction.AuctionStatus.ACTIVE
               and a.currentPrice < :amount
            """)
    int raiseCurrentPriceIfActive(Long id, BigDecimal amount);
}
