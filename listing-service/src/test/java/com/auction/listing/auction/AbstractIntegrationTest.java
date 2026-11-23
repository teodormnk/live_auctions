package com.auction.listing.auction;

import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.graphql.server.WebGraphQlHandler;
import org.springframework.graphql.test.tester.WebGraphQlTester;
import org.springframework.grpc.test.AutoConfigureInProcessTransport;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.auction.listing.MutableClock;
import com.auction.listing.TestcontainersConfiguration;
import com.auction.listing.bidding.BiddingClient;
import com.auction.listing.common.Caller;
import com.auction.listing.events.AuctionEventPublisher;

/**
 * Real app + real Postgres (Testcontainers). The scheduler is switched off and the clock is
 * a MutableClock, so each test moves time and calls AuctionLifecycleService itself.
 * Subclasses share one Spring context and one database container.
 */
@SpringBootTest(properties = {"listing.scheduler.enabled=false", "eureka.client.enabled=false"})
@AutoConfigureMockMvc
@AutoConfigureInProcessTransport   // gRPC server and clients talk in memory, no port is opened
@Import({TestcontainersConfiguration.class, AbstractIntegrationTest.TestClockConfig.class})
abstract class AbstractIntegrationTest {

    static final Instant T0 = Instant.parse("2030-01-01T10:00:00Z");

    @MockitoBean
    BiddingClient biddingClient;

    @MockitoBean
    AuctionEventPublisher eventPublisher;

    @Autowired
    MutableClock clock;

    @Autowired
    AuctionRepository repository;

    @Autowired
    AuctionLifecycleService lifecycleService;

    @Autowired
    WebGraphQlHandler graphQlHandler;

    @BeforeEach
    void resetState() {
        repository.deleteAll();
        clock.set(T0);
    }

    /**
     * A GraphQL client that sends the identity headers the API Gateway would set.
     * It goes through the same handler and interceptors as an HTTP request, without a server.
     * Pass null to leave a header out.
     */
    WebGraphQlTester graphQl(Long userId, String role) {
        return WebGraphQlTester.builder(graphQlHandler)
                .headers(headers -> {
                    if (userId != null) {
                        headers.add(Caller.USER_ID_HEADER, String.valueOf(userId));
                    }
                    if (role != null) {
                        headers.add(Caller.USER_ROLE_HEADER, role);
                    }
                })
                .build();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {

        // @Primary wins over the system clock from ClockConfig wherever a Clock is injected
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(T0);
        }
    }
}
