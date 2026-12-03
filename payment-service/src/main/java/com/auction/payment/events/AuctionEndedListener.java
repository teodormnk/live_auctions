package com.auction.payment.events;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.auction.payment.payment.PaymentService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** auction.ended with outcome SOLD -> a PENDING payment for the winner. NO_WINNER is ignored. */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuctionEndedListener {

    private final PaymentService payments;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = KafkaConfig.AUCTION_ENDED_TOPIC)
    public void onAuctionEnded(String json) throws JsonProcessingException {
        AuctionEnded event = objectMapper.readValue(json, AuctionEnded.class);
        if (!event.sold()) {
            log.info("Auction {} ended without a winner: nothing to pay", event.auctionId());
            return;
        }
        payments.createForSoldAuction(event);
    }
}
