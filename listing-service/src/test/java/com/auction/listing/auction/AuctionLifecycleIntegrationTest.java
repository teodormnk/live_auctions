package com.auction.listing.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.graphql.test.tester.GraphQlTester;

import com.auction.listing.bidding.HighestBid;
import com.auction.listing.events.AuctionActivated;
import com.auction.listing.events.AuctionEnded;

class AuctionLifecycleIntegrationTest extends AbstractIntegrationTest {

    @Test
    void auctionGoesFromScheduledToActiveToEndedWithWinner() {
        // Created through the API: starts in 1 minute, ends 10 minutes later, reserve price 150
        long id = graphQl(7L, "SELLER")
                .document("""
                        mutation($input: CreateAuctionInput!) { createAuction(input: $input) { id } }
                        """)
                .variable("input", Map.of(
                        "title", "Vintage watch", "startPrice", 100, "reservePrice", 150, "minIncrement", 5,
                        "startTime", "2030-01-01T10:01:00Z", "endTime", "2030-01-01T10:11:00Z"))
                .execute()
                .path("createAuction.id").entity(Long.class).get();
        getAuction(id).path("auction.status").entity(String.class).isEqualTo("SCHEDULED");

        // One second before the start nothing happens
        clock.set(T0.plus(Duration.ofSeconds(59)));
        assertThat(lifecycleService.activateDueAuctions()).isZero();

        clock.set(T0.plus(Duration.ofMinutes(1)));
        assertThat(lifecycleService.activateDueAuctions()).isEqualTo(1);
        getAuction(id).path("auction.status").entity(String.class).isEqualTo("ACTIVE");

        ArgumentCaptor<AuctionActivated> activated = ArgumentCaptor.forClass(AuctionActivated.class);
        verify(eventPublisher).publish(activated.capture());
        assertThat(activated.getValue().auctionId()).isEqualTo(id);

        // Not over yet one second before the end
        clock.set(T0.plus(Duration.ofMinutes(11)).minusSeconds(1));
        assertThat(lifecycleService.closeDueAuctions()).isZero();

        when(biddingClient.findHighestBid(id)).thenReturn(Optional.of(new HighestBid(42L, new BigDecimal("180.00"))));
        clock.set(T0.plus(Duration.ofMinutes(11)));
        assertThat(lifecycleService.closeDueAuctions()).isEqualTo(1);

        GraphQlTester.Response ended = getAuction(id);
        ended.path("auction.status").entity(String.class).isEqualTo("ENDED");
        ended.path("auction.outcome").entity(String.class).isEqualTo("SOLD");
        ended.path("auction.winnerId").entity(String.class).isEqualTo("42");
        assertThat(ended.path("auction.currentPrice").entity(BigDecimal.class).get()).isEqualByComparingTo("180.00");

        ArgumentCaptor<AuctionEnded> endedEvent = ArgumentCaptor.forClass(AuctionEnded.class);
        verify(eventPublisher).publish(endedEvent.capture());
        assertThat(endedEvent.getValue().winnerId()).isEqualTo(42L);
        assertThat(endedEvent.getValue().finalPrice()).isEqualByComparingTo("180.00");

        // Later runs leave the ended auction alone and send no more events
        clock.advance(Duration.ofMinutes(5));
        assertThat(lifecycleService.activateDueAuctions()).isZero();
        assertThat(lifecycleService.closeDueAuctions()).isZero();
        verify(eventPublisher, times(1)).publish(any(AuctionActivated.class));
        verify(eventPublisher, times(1)).publish(any(AuctionEnded.class));
    }

    private GraphQlTester.Response getAuction(long id) {
        return graphQl(null, null)
                .document("query($id: ID!) { auction(id: $id) { status outcome winnerId currentPrice } }")
                .variable("id", id)
                .execute();
    }
}
