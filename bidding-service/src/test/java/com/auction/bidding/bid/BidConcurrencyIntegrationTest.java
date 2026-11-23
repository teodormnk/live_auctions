package com.auction.bidding.bid;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.auction.bidding.bid.dto.PlaceBidRequest;
import com.auction.bidding.common.Caller;
import com.auction.bidding.common.Role;
import com.auction.bidding.listing.AuctionSnapshot;

class BidConcurrencyIntegrationTest extends AbstractIntegrationTest {
    @Autowired
    private BidService bidService;

    @Autowired
    private AuctionStateRepository stateRepository;

    @Autowired
    private BidRepository bidRepository;

    @Test
    void onlyOneOfTwoEqualConcurrentBidsSucceeds() throws Exception {
        AuctionSnapshot auction = new AuctionSnapshot(
                1L, 7L, "ACTIVE",
                new BigDecimal("100.00"), new BigDecimal("150.00"),
                new BigDecimal("10.00"), T0.minusSeconds(60),
                T0.plusSeconds(3600), new BigDecimal("100.00"));

        CyclicBarrier bothCalls = new CyclicBarrier(2);
        when(listingClient.getAuction(1L)).thenAnswer(invocation -> {
            bothCalls.await(5, TimeUnit.SECONDS);
            return auction;
        });

        AuctionState state = new AuctionState();
        state.setAuctionId(1L);
        state.setEnded(false);
        stateRepository.saveAndFlush(state);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        AtomicInteger successes = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        try {
            Future<?> first = pool.submit(() -> {
                try {
                    bidService.place(new PlaceBidRequest(1L, new BigDecimal("130.00")),
                            new Caller(11L, Role.BUYER));
                    successes.incrementAndGet();
                } catch (RuntimeException e) {
                    conflicts.incrementAndGet();
                }
            });
            Future<?> second = pool.submit(() -> {
                try {
                    bidService.place(new PlaceBidRequest(1L, new BigDecimal("130.00")),
                            new Caller(12L, Role.BUYER));
                    successes.incrementAndGet();
                } catch (RuntimeException e) {
                    conflicts.incrementAndGet();
                }
            });
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        assertThat(successes).hasValue(1);
        assertThat(conflicts).hasValue(1);
        assertThat(bidRepository.count()).isEqualTo(1);

        AuctionState finalState = stateRepository.findById(1L).orElseThrow();
        assertThat(finalState.getHighestAmount()).isEqualByComparingTo("130.00");
        Bid highest = bidRepository.findTopByAuctionIdOrderByAmountDescPlacedAtAsc(1L).orElseThrow();
        assertThat(highest.getStatus()).isEqualTo(BidStatus.HIGHEST);
    }
}
