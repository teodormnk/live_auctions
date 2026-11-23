package com.auction.bidding.bid;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.auction.bidding.MutableClock;
import com.auction.bidding.TestcontainersConfiguration;
import com.auction.bidding.events.BiddingEventPublisher;
import com.auction.bidding.listing.ListingClient;

@SpringBootTest(properties = {
        "eureka.client.enabled=false",
        "bidding.events.publisher=log"
})
@Import({TestcontainersConfiguration.class, AbstractIntegrationTest.TestClockConfig.class})
abstract class AbstractIntegrationTest {
    static final Instant T0 = Instant.parse("2030-01-01T10:00:00Z");

    @Autowired
    BidRepository bidRepository;

    @Autowired
    AuctionStateRepository stateRepository;

    @MockitoBean
    ListingClient listingClient;

    @MockitoBean
    BiddingEventPublisher eventPublisher;

    @BeforeEach
    void resetState() {
        bidRepository.deleteAll();
        stateRepository.deleteAll();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(T0);
        }
    }
}
