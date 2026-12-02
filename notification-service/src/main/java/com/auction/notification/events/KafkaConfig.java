package com.auction.notification.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

import com.fasterxml.jackson.core.JsonProcessingException;

import lombok.extern.slf4j.Slf4j;

/**
 * Topics this service reads. Every event is a JSON string with no type headers and the auction id
 * as key (same format as listing-service's KafkaAuctionEventPublisher), so all events of one
 * auction arrive in order. The consumer group is "notification-service" (application.yml).
 */
@Slf4j
@Configuration
public class KafkaConfig {

    public static final String AUCTION_ACTIVATED_TOPIC = "auction.activated";
    public static final String AUCTION_ENDED_TOPIC = "auction.ended";
    public static final String BID_PLACED_TOPIC = "bid.placed";
    public static final String BIDDER_OUTBID_TOPIC = "bidder.outbid";
    public static final String PAYMENT_PENDING_TOPIC = "payment.pending";
    public static final String PAYMENT_COMPLETED_TOPIC = "payment.completed";
    public static final String PAYMENT_FAILED_TOPIC = "payment.failed";

    /*
     * The producers create their topics too; declaring them here as well (same settings) means
     * the listeners don't fail on startup when notification-service starts first.
     */
    @Bean
    public NewTopic auctionActivatedTopic() {
        return topic(AUCTION_ACTIVATED_TOPIC);
    }

    @Bean
    public NewTopic auctionEndedTopic() {
        return topic(AUCTION_ENDED_TOPIC);
    }

    @Bean
    public NewTopic bidPlacedTopic() {
        return topic(BID_PLACED_TOPIC);
    }

    @Bean
    public NewTopic bidderOutbidTopic() {
        return topic(BIDDER_OUTBID_TOPIC);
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
     * A failing message is retried 3 times, 1 s apart (e.g. the database was briefly down), then
     * logged and skipped so it doesn't block the partition. Malformed JSON is skipped at once.
     * Spring Boot plugs this bean into the default listener container factory.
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

    // 3 partitions / 1 replica, like listing-service (one broker)
    private static NewTopic topic(String name) {
        return TopicBuilder.name(name).partitions(3).replicas(1).build();
    }
}
