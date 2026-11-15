package com.auction.listing.auction;

import static com.auction.listing.auction.AuctionFixtures.auction;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import com.auction.listing.bidding.HighestBid;
import com.auction.listing.events.AuctionEnded;

/**
 * Two scheduler runs (as if from two listing-service instances) try to close the same auction
 * at the same moment. Only one may succeed, and only one AuctionEnded may be published.
 */
class AuctionCloseConcurrencyTest extends AbstractIntegrationTest {

    @Test
    void overlappingRunsCloseTheAuctionExactlyOnce() throws Exception {
        Long id = repository.save(auction(null, AuctionStatus.ACTIVE, T0.minus(Duration.ofMinutes(10)), T0)).getId();

        // Each run asks bidding-service for the highest bid after reading the auction as ACTIVE
        // and before its UPDATE. The barrier holds both runs there until both have arrived, so
        // they really overlap: both believe the auction is still open when they try to close it.
        CyclicBarrier bothRunsReadTheAuction = new CyclicBarrier(2);
        when(biddingClient.findHighestBid(id)).thenAnswer(invocation -> {
            bothRunsReadTheAuction.await(5, TimeUnit.SECONDS);
            return Optional.of(new HighestBid(42L, new BigDecimal("200.00")));
        });

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first = pool.submit(lifecycleService::closeDueAuctions);
            Future<Integer> second = pool.submit(lifecycleService::closeDueAuctions);

            int closed = first.get(10, TimeUnit.SECONDS) + second.get(10, TimeUnit.SECONDS);
            assertThat(closed).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        verify(biddingClient, times(2)).findHighestBid(id);
        verify(eventPublisher, times(1)).publish(any(AuctionEnded.class));

        Auction closed = repository.findById(id).orElseThrow();
        assertThat(closed.getStatus()).isEqualTo(AuctionStatus.ENDED);
        assertThat(closed.getOutcome()).isEqualTo(AuctionOutcome.SOLD);
        assertThat(closed.getWinnerId()).isEqualTo(42L);
        assertThat(closed.getCurrentPrice()).isEqualByComparingTo("200.00");
        assertThat(closed.getVersion()).isEqualTo(1L);
    }
}
