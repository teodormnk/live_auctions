package com.auction.payment.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import com.fasterxml.jackson.core.JsonProcessingException;

import lombok.extern.slf4j.Slf4j;

/**
 * Topics of payment-service. Events are JSON strings without type headers, keyed by the auction id,
 * like every other service (listing-service's KafkaAuctionEventPublisher).
 */
@Slf4j
@Configuration
public class KafkaConfig {

    /** Read: listing-service publishes it when an auction ends. */
    public static final String AUCTION_ENDED_TOPIC = "auction.ended";

    /** Written by this service; read by notification-service. */
    public static final String PAYMENT_PENDING_TOPIC = "payment.pending";
    public static final String PAYMENT_COMPLETED_TOPIC = "payment.completed";
    public static final String PAYMENT_FAILED_TOPIC = "payment.failed";

    @Bean
    public NewTopic auctionEndedTopic() {
        return topic(AUCTION_ENDED_TOPIC);
    }

    @Bean
    public NewTopic paymentPendingTopic() {
        return topic(PAYMENT_PENDING_TOPIC);
    }

    @Bean
    public NewTopic paymentCompletedTopic() {
        return topic(PAYMENT_COMPLETED_TOPIC);
    }

    @Bean
    public NewTopic paymentFailedTopic() {
        return topic(PAYMENT_FAILED_TOPIC);
    }

    /**
     * A failing message is retried 3 times, 1 s apart (database or Stripe briefly down), then logged
     * and skipped so it doesn't block the partition. Malformed JSON is skipped at once.
     */
    @Bean
    public DefaultErrorHandler kafkaErrorHandler() {
        DefaultErrorHandler handler = new DefaultErrorHandler(
                (record, error) -> log.error("Giving up on {} offset {} value {}", record.topic(), record.offset(),
                        record.value(), error),
                new FixedBackOff(1000L, 3));
        handler.addNotRetryableExceptions(JsonProcessingException.class);
        return handler;
    }

    // 3 partitions / 1 replica, like the other services (one broker)
    private static NewTopic topic(String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }
}
