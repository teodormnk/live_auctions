package com.auction.listing.auction;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface AuctionRepository extends JpaRepository<Auction, Long> {

    List<Auction> findAllByOrderByStartTimeAsc();

    List<Auction> findByStatusOrderByStartTimeAsc(AuctionStatus status);

    /**
     * Changes the status only if it is still {@code from}. Returns the number of updated rows:
     * 0 means someone else (another request or scheduler instance) changed it first.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update Auction a
               set a.status = :to, a.version = a.version + 1
             where a.id = :id and a.status = :from
            """)
    int updateStatus(Long id, AuctionStatus from, AuctionStatus to);
}
