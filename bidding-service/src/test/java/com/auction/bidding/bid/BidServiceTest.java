package com.auction.bidding.bid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.auction.bidding.bid.dto.PlaceBidRequest;
import com.auction.bidding.common.Caller;
import com.auction.bidding.common.Role;
import com.auction.bidding.events.BiddingEventPublisher;
import com.auction.bidding.events.BidPlaced;
import com.auction.bidding.events.BidderOutbid;
import com.auction.bidding.listing.AuctionSnapshot;
import com.auction.bidding.listing.ListingClient;

@ExtendWith(MockitoExtension.class)
class BidServiceTest {
    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");

    @Mock
    private BidRepository bidRepository;
    @Mock
    private AuctionStateRepository stateRepository;
    @Mock
    private ListingClient listingClient;
    @Mock
    private BiddingEventPublisher eventPublisher;

    private BidService service;

    @BeforeEach
    void setUp() {
        service = new BidService(bidRepository, stateRepository, listingClient, eventPublisher,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void rejectsSellerBiddingOnOwnAuction() {
        AuctionSnapshot auction = auction(7L);
        when(listingClient.getAuction(1L)).thenReturn(auction);

        assertThatThrownBy(() -> service.place(new PlaceBidRequest(1L, new BigDecimal("110.00")),
                new Caller(7L, Role.BUYER)))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Seller cannot bid on their own auction");
    }

    @Test
    void rejectsBidBelowMinimumIncrement() {
        AuctionSnapshot auction = auction(7L);
        when(listingClient.getAuction(1L)).thenReturn(auction);

        AuctionState state = new AuctionState();
        state.setAuctionId(1L);
        state.setHighestAmount(new BigDecimal("120.00"));
        state.setHighestBidId(30L);
        when(stateRepository.findByAuctionIdForUpdate(1L)).thenReturn(Optional.of(state));

        assertThatThrownBy(() -> service.place(new PlaceBidRequest(1L, new BigDecimal("125.00")),
                new Caller(12L, Role.BUYER)))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Bid must be at least 130.00");
    }

    @Test
    void acceptsBidAndPublishesEvents() {
        AuctionSnapshot auction = auction(7L);
        when(listingClient.getAuction(1L)).thenReturn(auction);

        AuctionState state = new AuctionState();
        state.setAuctionId(1L);
        state.setHighestAmount(new BigDecimal("120.00"));
        state.setHighestBidId(30L);
        when(stateRepository.findByAuctionIdForUpdate(1L)).thenReturn(Optional.of(state));

        Bid bid = new Bid();
        bid.setId(31L);
        bid.setAuctionId(1L);
        bid.setBidderId(12L);
        bid.setAmount(new BigDecimal("130.00"));
        bid.setPlacedAt(NOW);
        bid.setStatus(BidStatus.HIGHEST);
        when(bidRepository.saveAndFlush(any(Bid.class))).thenReturn(bid);

        Bid previous = new Bid();
        previous.setId(30L);
        previous.setBidderId(11L);
        previous.setStatus(BidStatus.HIGHEST);
        when(bidRepository.findById(30L)).thenReturn(Optional.of(previous));

        var response = service.place(new PlaceBidRequest(1L, new BigDecimal("130.00")),
                new Caller(12L, Role.BUYER));

        assertThat(response.status()).isEqualTo(BidStatus.HIGHEST);
        assertThat(response.amount()).isEqualByComparingTo("130.00");
        verify(bidRepository).updateStatus(30L, BidStatus.OUTBID);
        verify(stateRepository).saveAndFlush(state);
        verify(eventPublisher).publish(any(BidPlaced.class));
        verify(eventPublisher).publish(any(BidderOutbid.class));
    }

    private AuctionSnapshot auction(Long sellerId) {
        return new AuctionSnapshot(1L, sellerId, "ACTIVE",
                new BigDecimal("100.00"), new BigDecimal("150.00"),
                new BigDecimal("10.00"), NOW.minusSeconds(60),
                NOW.plusSeconds(3600), new BigDecimal("100.00"));
    }
}
