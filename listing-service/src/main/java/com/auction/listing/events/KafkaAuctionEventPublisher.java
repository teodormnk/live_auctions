package com.auction.listing.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Sends events as JSON strings. We serialize with Spring's ObjectMapper ourselves (dates as
 * ISO strings, same JSON as the log publisher) and send no Java type headers, so consumers
 * only need a class with the same fields.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "listing.events.publisher", havingValue = "kafka")
@RequiredArgsConstructor
public class KafkaAuctionEventPublisher implements AuctionEventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Override
    public void publish(AuctionActivated event) {
        send(KafkaConfig.AUCTION_ACTIVATED_TOPIC, event.auctionId(), event);
    }

    @Override
    public void publish(AuctionEnded event) {
        send(KafkaConfig.AUCTION_ENDED_TOPIC, event.auctionId(), event);
    }

    /*
     * The key is the auction id: Kafka keeps messages with the same key in the same partition,
     * so consumers see the events of one auction in order.
     * No outbox: if Kafka is unreachable the event is lost; it is logged in full so it can be
     * found and replayed by hand (README, question 23).
     */
    private void send(String topic, Long auctionId, Object event) {
        String json;
        try {
            json = objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            log.error("Could not serialize {} for {}", event, topic, e);
            return;
        }

        try {
            kafkaTemplate.send(topic, String.valueOf(auctionId), json).whenComplete((result, error) -> {
                if (error != null) {
                    log.error("Could not publish to {} {}", topic, json, error);
                } else {
                    log.info("Published to {} {}", topic, json);
                }
            });
        } catch (RuntimeException e) {
            log.error("Could not publish to {} {}", topic, json, e);
        }
    }
}
