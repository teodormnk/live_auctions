package com.auction.bidding.bid;

import java.math.BigDecimal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "auction_state")
@Getter
@Setter
@NoArgsConstructor
public class AuctionState {
    @Id
    private Long auctionId;

    private Long highestBidId;

    @Column(precision = 12, scale = 2)
    private BigDecimal highestAmount;

    @Column(nullable = false)
    private boolean ended;

    @Version
    private Long version;
}
