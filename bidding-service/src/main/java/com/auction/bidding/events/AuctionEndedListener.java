package com.auction.bidding.events;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.auction.bidding.bid.BidService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "bidding.events.publisher", havingValue = "kafka")
public class AuctionEndedListener {
    private final BidService bidService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = KafkaEventConfig.AUCTION_ENDED_TOPIC, groupId = "${spring.kafka.consumer.group-id}")
    public void onAuctionEnded(String json) {
        try {
            AuctionEnded event = objectMapper.readValue(json, AuctionEnded.class);
            bidService.markEnded(event.auctionId());
            log.info("Marked auction {} as ended in bidding-service", event.auctionId());
        } catch (JsonProcessingException exception) {
            log.error("Could not deserialize auction.ended event: {}", json, exception);
            throw new IllegalArgumentException("Invalid auction.ended event", exception);
        }
    }
}
