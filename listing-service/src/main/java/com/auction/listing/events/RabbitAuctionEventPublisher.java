package com.auction.listing.events;

import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
@ConditionalOnProperty(name = "listing.events.publisher", havingValue = "rabbit")
@RequiredArgsConstructor
public class RabbitAuctionEventPublisher implements AuctionEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    @Override
    public void publish(AuctionActivated event) {
        send(RabbitConfig.AUCTION_ACTIVATED_KEY, event);
    }

    @Override
    public void publish(AuctionEnded event) {
        send(RabbitConfig.AUCTION_ENDED_KEY, event);
    }

    // No outbox: if the broker is down the event is lost (README, question 23). The full
    // event is logged so it can be found and replayed by hand.
    private void send(String routingKey, Object event) {
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, routingKey, event);
            log.info("Published {} {}", routingKey, event);
        } catch (AmqpException e) {
            log.error("Could not publish {} {}", routingKey, event, e);
        }
    }
}
