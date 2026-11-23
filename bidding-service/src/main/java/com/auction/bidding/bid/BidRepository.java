package com.auction.bidding.bid;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface BidRepository extends JpaRepository<Bid, Long> {
    Optional<Bid> findTopByAuctionIdOrderByAmountDescPlacedAtAsc(Long auctionId);

    @Modifying
    @Query("update Bid b set b.status = :status where b.id = :id")
    int updateStatus(Long id, BidStatus status);
}
