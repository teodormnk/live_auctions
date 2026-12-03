package com.auction.listing.auction;

import static com.auction.listing.auction.AuctionFixtures.SELLER_ID;
import static com.auction.listing.auction.AuctionFixtures.START_PRICE;
import static com.auction.listing.auction.AuctionFixtures.auction;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.auction.listing.bidding.BiddingClient;
import com.auction.listing.bidding.HighestBid;
import com.auction.listing.events.AuctionActivated;
import com.auction.listing.events.AuctionEnded;
import com.auction.listing.events.AuctionEventPublisher;

/**
 * Scheduler transitions with a fixed clock. The repository queries are stubbed with exactly
 * NOW, so these tests also check that the service asks for "due" auctions using the clock.
 */
@ExtendWith(MockitoExtension.class)
class AuctionLifecycleServiceTest {

    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final Long BIDDER_ID = 42L;

    @Mock
    private AuctionRepository repository;
    @Mock
    private BiddingClient biddingClient;
    @Mock
    private AuctionEventPublisher eventPublisher;

    private AuctionLifecycleService service;

    @BeforeEach
    void setUp() {
        service = new AuctionLifecycleService(repository, biddingClient, eventPublisher,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    // --- SCHEDULED -> ACTIVE

    @Test
    void activatesAuctionWhoseStartTimeHasCome() {
        Auction due = auction(1L, AuctionStatus.SCHEDULED, NOW, NOW.plusSeconds(600));
        when(repository.findByStatusAndStartTimeLessThanEqual(AuctionStatus.SCHEDULED, NOW)).thenReturn(List.of(due));
        when(repository.updateStatus(1L, AuctionStatus.SCHEDULED, AuctionStatus.ACTIVE)).thenReturn(1);

        assertThat(service.activateDueAuctions()).isEqualTo(1);

        ArgumentCaptor<AuctionActivated> event = ArgumentCaptor.forClass(AuctionActivated.class);
        verify(eventPublisher).publish(event.capture());
        assertThat(event.getValue()).isEqualTo(new AuctionActivated(1L, SELLER_ID, "Vintage watch",
                START_PRICE, NOW.plusSeconds(600), NOW));
    }

    @Test
    void doesNothingWhenNoAuctionIsDueToStart() {
        when(repository.findByStatusAndStartTimeLessThanEqual(AuctionStatus.SCHEDULED, NOW)).thenReturn(List.of());

        assertThat(service.activateDueAuctions()).isZero();
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void noActivatedEventIfAnotherRunActivatedItFirst() {
        Auction due = auction(1L, AuctionStatus.SCHEDULED, NOW, NOW.plusSeconds(600));
        when(repository.findByStatusAndStartTimeLessThanEqual(AuctionStatus.SCHEDULED, NOW)).thenReturn(List.of(due));
        when(repository.updateStatus(1L, AuctionStatus.SCHEDULED, AuctionStatus.ACTIVE)).thenReturn(0);

        assertThat(service.activateDueAuctions()).isZero();
        verifyNoInteractions(eventPublisher);
    }

    // --- ACTIVE -> ENDED

    @Test
    void closesAsSoldWhenHighestBidBeatsReservePrice() {
        givenActiveAuctionDueToEnd(1L);
        givenHighestBid(1L, "180.00");
        when(repository.closeIfActive(1L, AuctionOutcome.SOLD, BIDDER_ID, new BigDecimal("180.00"))).thenReturn(1);

        assertThat(service.closeDueAuctions()).isEqualTo(1);
        assertThat(publishedEndedEvent()).isEqualTo(new AuctionEnded(1L, SELLER_ID, "Vintage watch",
                AuctionOutcome.SOLD, BIDDER_ID, new BigDecimal("180.00"), NOW));
    }

    @Test
    void closesAsSoldWhenHighestBidEqualsReservePrice() {
        givenActiveAuctionDueToEnd(1L);
        givenHighestBid(1L, "150.00");
        when(repository.closeIfActive(1L, AuctionOutcome.SOLD, BIDDER_ID, new BigDecimal("150.00"))).thenReturn(1);

        assertThat(service.closeDueAuctions()).isEqualTo(1);
        assertThat(publishedEndedEvent().outcome()).isEqualTo(AuctionOutcome.SOLD);
    }

    @Test
    void closesWithNoWinnerWhenHighestBidIsBelowReservePrice() {
        givenActiveAuctionDueToEnd(1L);
        givenHighestBid(1L, "149.99");
        // Unsold, but the stored price is the highest bid from bidding-service, not our maybe-stale currentPrice
        when(repository.closeIfActive(1L, AuctionOutcome.NO_WINNER, null, new BigDecimal("149.99"))).thenReturn(1);

        assertThat(service.closeDueAuctions()).isEqualTo(1);
        assertThat(publishedEndedEvent()).isEqualTo(new AuctionEnded(1L, SELLER_ID, "Vintage watch",
                AuctionOutcome.NO_WINNER, null, null, NOW));
    }

    @Test
    void closesWithNoWinnerWhenThereAreNoBids() {
        givenActiveAuctionDueToEnd(1L);
        when(biddingClient.findHighestBid(1L)).thenReturn(Optional.empty());
        when(repository.closeIfActive(1L, AuctionOutcome.NO_WINNER, null, START_PRICE)).thenReturn(1);

        assertThat(service.closeDueAuctions()).isEqualTo(1);
        assertThat(publishedEndedEvent().outcome()).isEqualTo(AuctionOutcome.NO_WINNER);
    }

    @Test
    void noEndedEventIfAnotherRunClosedItFirst() {
        givenActiveAuctionDueToEnd(1L);
        givenHighestBid(1L, "180.00");
        when(repository.closeIfActive(1L, AuctionOutcome.SOLD, BIDDER_ID, new BigDecimal("180.00"))).thenReturn(0);

        assertThat(service.closeDueAuctions()).isZero();
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void biddingFailureLeavesAuctionActiveAndOtherAuctionsAreStillClosed() {
        Auction failing = auction(1L, AuctionStatus.ACTIVE, NOW.minusSeconds(600), NOW);
        Auction ok = auction(2L, AuctionStatus.ACTIVE, NOW.minusSeconds(600), NOW);
        when(repository.findByStatusAndEndTimeLessThanEqual(AuctionStatus.ACTIVE, NOW)).thenReturn(List.of(failing, ok));
        when(biddingClient.findHighestBid(1L)).thenThrow(new IllegalStateException("bidding-service is down"));
        when(biddingClient.findHighestBid(2L)).thenReturn(Optional.empty());
        when(repository.closeIfActive(2L, AuctionOutcome.NO_WINNER, null, START_PRICE)).thenReturn(1);

        assertThat(service.closeDueAuctions()).isEqualTo(1);
        verify(repository, never()).closeIfActive(eq(1L), any(), any(), any());
        assertThat(publishedEndedEvent().auctionId()).isEqualTo(2L);
    }

    private void givenActiveAuctionDueToEnd(Long id) {
        Auction due = auction(id, AuctionStatus.ACTIVE, NOW.minusSeconds(600), NOW);
        when(repository.findByStatusAndEndTimeLessThanEqual(AuctionStatus.ACTIVE, NOW)).thenReturn(List.of(due));
    }

    private void givenHighestBid(Long auctionId, String amount) {
        when(biddingClient.findHighestBid(auctionId))
                .thenReturn(Optional.of(new HighestBid(BIDDER_ID, new BigDecimal(amount))));
    }

    private AuctionEnded publishedEndedEvent() {
        ArgumentCaptor<AuctionEnded> event = ArgumentCaptor.forClass(AuctionEnded.class);
        verify(eventPublisher).publish(event.capture());
        return event.getValue();
    }
}
