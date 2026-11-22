package com.auction.bidding.bid;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface AuctionStateRepository extends JpaRepository<AuctionState, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from AuctionState s where s.auctionId = :auctionId")
    Optional<AuctionState> findByAuctionIdForUpdate(Long auctionId);
}
