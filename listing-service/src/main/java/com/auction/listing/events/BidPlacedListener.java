package com.auction.listing.events;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.auction.listing.auction.AuctionRepository;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "listing.events.publisher", havingValue = "rabbit")
public class BidPlacedListener {
    private final AuctionRepository auctionRepository;

    @RabbitListener(queues = "listing.bid.placed")
    public void onBidPlaced(BidPlaced event) {
        auctionRepository.updateCurrentPriceIfActive(event.auctionId(), event.amount());
    }
}
