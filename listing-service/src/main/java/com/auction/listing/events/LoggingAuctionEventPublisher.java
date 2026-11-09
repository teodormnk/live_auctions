package com.auction.listing.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** Writes events to the log as JSON, for running without RabbitMQ. */
@Slf4j
@Component
@ConditionalOnProperty(name = "listing.events.publisher", havingValue = "log", matchIfMissing = true)
@RequiredArgsConstructor
public class LoggingAuctionEventPublisher implements AuctionEventPublisher {

    private final ObjectMapper objectMapper;

    @Override
    public void publish(AuctionActivated event) {
        log("AuctionActivated", event);
    }

    @Override
    public void publish(AuctionEnded event) {
        log("AuctionEnded", event);
    }

    private void log(String type, Object event) {
        try {
            log.info("{} {}", type, objectMapper.writeValueAsString(event));
        } catch (JsonProcessingException e) {
            log.error("Could not serialize {} {}", type, event, e);
        }
    }
}
