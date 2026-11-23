package com.auction.listing.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * The topics listing-service publishes to. Spring creates them on startup if they don't exist.
 * Each consumer service reads them with its own consumer group (e.g. "notification-service"),
 * so every service gets every event.
 */
@Configuration
@ConditionalOnProperty(name = "listing.events.publisher", havingValue = "kafka")
public class KafkaConfig {

    public static final String AUCTION_ACTIVATED_TOPIC = "auction.activated";
    public static final String AUCTION_ENDED_TOPIC = "auction.ended";

    // 3 partitions let a consumer service run up to 3 instances; 1 replica because we run one broker
    @Bean
    public NewTopic auctionActivatedTopic() {
        return TopicBuilder.name(AUCTION_ACTIVATED_TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic auctionEndedTopic() {
        return TopicBuilder.name(AUCTION_ENDED_TOPIC).partitions(3).replicas(1).build();
    }
}
