package com.auction.bidding.events;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@ConditionalOnProperty(name = "bidding.events.publisher", havingValue = "rabbit")
@RequiredArgsConstructor
public class RabbitBiddingEventPublisher implements BiddingEventPublisher {
    private final RabbitTemplate rabbitTemplate;

    @Override
    public void publish(BidPlaced event) {
        send(RabbitConfig.BID_PLACED_KEY, event);
    }

    @Override
    public void publish(BidderOutbid event) {
        send(RabbitConfig.BIDDER_OUTBID_KEY, event);
    }

    private void send(String routingKey, Object event) {
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, routingKey, event);
            log.info("Published {} {}", routingKey, event);
        } catch (AmqpException e) {
            log.error("Could not publish {} {}", routingKey, event, e);
        }
    }
}
