package com.auction.bidding.events;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.auction.bidding.bid.BidService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "bidding.events.publisher", havingValue = "rabbit")
public class AuctionEndedListener {
    private final BidService bidService;

    @RabbitListener(queues = "bidding.auction-ended")
    public void onAuctionEnded(AuctionEnded event) {
        bidService.markEnded(event.auctionId());
        log.info("Marked auction {} as ended in bidding-service", event.auctionId());
    }
}
