package com.auction.bidding.events;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@ConditionalOnProperty(name = "bidding.events.publisher", havingValue = "kafka")
public class KafkaEventConfig {
    public static final String BID_PLACED_TOPIC = "bid.placed";
    public static final String BIDDER_OUTBID_TOPIC = "bidder.outbid";
    public static final String AUCTION_ENDED_TOPIC = "auction.ended";

    @Bean
    NewTopic bidPlacedTopic() {
        return TopicBuilder.name(BID_PLACED_TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic bidderOutbidTopic() {
        return TopicBuilder.name(BIDDER_OUTBID_TOPIC).partitions(3).replicas(1).build();
    }

    @Bean
    NewTopic auctionEndedTopic() {
        return TopicBuilder.name(AUCTION_ENDED_TOPIC).partitions(3).replicas(1).build();
    }
}
