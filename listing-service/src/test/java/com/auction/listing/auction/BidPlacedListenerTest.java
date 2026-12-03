package com.auction.listing.auction;

import static com.auction.listing.auction.AuctionFixtures.auction;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.auction.listing.events.BidPlacedListener;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The rules of BidPlacedListener against the real database, calling it directly with the JSON
 * that bidding-service sends. KafkaEventsIntegrationTest checks that Kafka delivers it there.
 */
class BidPlacedListenerTest extends AbstractIntegrationTest {

    @Autowired
    ObjectMapper objectMapper;

    private BidPlacedListener listener;

    @BeforeEach
    void createListener() {
        listener = new BidPlacedListener(repository, objectMapper);
    }

    @Test
    void raisesTheCurrentPriceOfAnActiveAuction() {
        Long id = save(AuctionStatus.ACTIVE);

        listener.onBidPlaced(bid(id, "120.50"));

        assertThat(price(id)).isEqualByComparingTo("120.50");
    }

    @Test
    void priceNeverGoesDownForDuplicateOrLateBids() {
        Long id = save(AuctionStatus.ACTIVE);
        listener.onBidPlaced(bid(id, "130.00"));

        listener.onBidPlaced(bid(id, "125.00"));   // an older bid delivered late
        listener.onBidPlaced(bid(id, "130.00"));   // the same bid delivered twice

        Auction auction = repository.findById(id).orElseThrow();
        assertThat(auction.getCurrentPrice()).isEqualByComparingTo("130.00");
        assertThat(auction.getVersion()).as("only the first bid changed the row").isEqualTo(1L);
    }

    @Test
    void ignoresBidsForAuctionsThatAreNotActive() {
        for (AuctionStatus status : new AuctionStatus[] {AuctionStatus.SCHEDULED, AuctionStatus.ENDED,
                AuctionStatus.CANCELLED}) {
            Long id = save(status);

            listener.onBidPlaced(bid(id, "500.00"));

            assertThat(price(id)).as(status.name()).isEqualByComparingTo(AuctionFixtures.START_PRICE);
        }
    }

    @Test
    void badMessagesAreSkippedWithoutThrowing() {
        // Throwing would make Kafka retry the same message instead of moving on
        assertThatCode(() -> {
            listener.onBidPlaced("not json");
            listener.onBidPlaced("{\"bidderId\": 42, \"amount\": 120.00}");   // no auctionId
            listener.onBidPlaced(bid(999_999L, "120.00"));                    // unknown auction
        }).doesNotThrowAnyException();
    }

    private Long save(AuctionStatus status) {
        return repository.save(auction(null, status, T0, T0.plus(Duration.ofMinutes(10)))).getId();
    }

    private java.math.BigDecimal price(Long id) {
        return repository.findById(id).orElseThrow().getCurrentPrice();
    }

    /** The JSON bidding-service publishes on bid.placed. */
    private static String bid(Long auctionId, String amount) {
        return """
                {"auctionId": %d, "bidderId": 42, "amount": %s, "timestamp": "2030-01-01T10:05:00Z"}
                """.formatted(auctionId, amount);
    }
}
