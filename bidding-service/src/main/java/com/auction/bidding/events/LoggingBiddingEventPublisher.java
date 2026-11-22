package com.auction.bidding.events;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@ConditionalOnProperty(name = "bidding.events.publisher", havingValue = "log", matchIfMissing = true)
public class LoggingBiddingEventPublisher implements BiddingEventPublisher {
    @Override
    public void publish(BidPlaced event) {
        log.info("BidPlaced {}", event);
    }

    @Override
    public void publish(BidderOutbid event) {
        log.info("BidderOutbid {}", event);
    }
}
