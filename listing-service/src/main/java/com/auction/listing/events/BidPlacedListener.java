package com.auction.listing.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.auction.listing.auction.AuctionRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Keeps an ACTIVE auction's currentPrice at its highest bid, so GraphQL clients see the price
 * move while the auction runs. bid.placed is published by bidding-service (key = auction id,
 * value = JSON). Only active when Kafka is in use (listing.events.publisher=kafka).
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "listing.events.publisher", havingValue = "kafka")
@RequiredArgsConstructor
public class BidPlacedListener {

    public static final String BID_PLACED_TOPIC = "bid.placed";

    private final AuctionRepository repository;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = BID_PLACED_TOPIC)
    public void onBidPlaced(String json) {
        BidPlaced bid;
        try {
            bid = objectMapper.readValue(json, BidPlaced.class);
        } catch (JsonProcessingException e) {
            // Skip it: retrying a message that can't be read would only block the ones after it
            log.error("Ignoring unreadable bid.placed message: {}", json, e);
            return;
        }
        if (bid.auctionId() == null || bid.amount() == null) {
            log.error("Ignoring bid.placed without auctionId or amount: {}", json);
            return;
        }

        if (repository.raiseCurrentPriceIfActive(bid.auctionId(), bid.amount()) == 1) {
            log.info("Auction {} current price is now {}", bid.auctionId(), bid.amount());
        } else {
            // Normal for duplicates, out-of-order bids, or a bid that arrives after the auction closed
            log.debug("bid.placed for auction {} ({}) changed nothing", bid.auctionId(), bid.amount());
        }
    }
}
