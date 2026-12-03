package com.auction.payment;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.graphql.server.WebGraphQlHandler;
import org.springframework.graphql.test.tester.WebGraphQlTester;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;

import com.auction.payment.common.Caller;
import com.auction.payment.payment.PaymentRepository;

/**
 * Real app + real Postgres and Kafka (Testcontainers), simulated payment provider.
 * Subclasses share one Spring context and the same containers.
 */
@SpringBootTest(properties = {"eureka.client.enabled=false", "payment.provider=simulated",
        "payment.stripe-webhook-secret=" + AbstractIntegrationTest.WEBHOOK_SECRET})
@AutoConfigureMockMvc
@Import(AbstractIntegrationTest.Containers.class)
public abstract class AbstractIntegrationTest {

    public static final String WEBHOOK_SECRET = "whsec_test_secret";

    // Started once for all subclasses and stopped when the JVM exits
    @ServiceConnection
    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka:3.9.1");

    static {
        KAFKA.start();
    }

    @Autowired
    protected PaymentRepository repository;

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

    @TestConfiguration(proxyBeanMethods = false)
    static class Containers {

        @Bean
        @ServiceConnection
        PostgreSQLContainer<?> postgresContainer() {
            return new PostgreSQLContainer<>("postgres:16");
        }
    }
}
