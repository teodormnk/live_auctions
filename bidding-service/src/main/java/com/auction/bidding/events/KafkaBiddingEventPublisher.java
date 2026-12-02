package com.auction.bidding.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "bidding.events.publisher", havingValue = "kafka")
public class KafkaBiddingEventPublisher implements BiddingEventPublisher {
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public void publish(BidPlaced event) {
        send(KafkaEventConfig.BID_PLACED_TOPIC, event.auctionId(), event);
    }

    @Override
    public void publish(BidderOutbid event) {
        send(KafkaEventConfig.BIDDER_OUTBID_TOPIC, event.auctionId(), event);
    }

    private void send(String topic, Long auctionId, Object event) {
        final String json;
        try{
            json = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            log.error("Could not serialize event for topic {}", topic, exception);
            return;
        }

        try {
            kafkaTemplate.send(topic, String.valueOf(auctionId), json).whenComplete((result, error) -> {
                if (error != null) {
                    log.error("Could not publish to {}: {}", topic, json, error);
                } else {
                    log.info("Published to {}: {}", topic, json);
                }
            });
        } catch (KafkaException exception) {
            log.error("Could not publish to {}: {}", topic, json, exception);
        }
    }
}
