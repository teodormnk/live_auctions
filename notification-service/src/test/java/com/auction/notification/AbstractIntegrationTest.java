package com.auction.notification;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.server.WebGraphQlHandler;
import org.springframework.graphql.test.tester.WebGraphQlTester;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;

import com.auction.notification.common.Caller;
import com.auction.notification.listing.ListingClient;

/**
 * Real app + real Postgres and Kafka (Testcontainers). listing-service is mocked (gRPC).
 * Subclasses share one Spring context and the same containers.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@Import(TestcontainersConfiguration.class)
public abstract class AbstractIntegrationTest {

    // Started once for all subclasses and stopped when the JVM exits
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    static {
        KAFKA.start();
    }

    @MockitoBean
    protected ListingClient listingClient;

    @Autowired
    protected NotificationRepository repository;

    @Autowired
    protected WebGraphQlHandler graphQlHandler;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    /** A GraphQL client sending the identity headers the API Gateway would set; null leaves one out. */
    protected WebGraphQlTester graphQl(Long userId, String role) {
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
}
