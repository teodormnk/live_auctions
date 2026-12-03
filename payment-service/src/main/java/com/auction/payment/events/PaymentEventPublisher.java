package com.auction.payment.events;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import com.auction.payment.payment.Payment;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Publishes the payment's current state to payment.pending / payment.completed / payment.failed.
 * Never throws: the payment is already saved, so a Kafka failure is logged in full (to be replayed
 * by hand) instead of undoing it. No outbox, as in listing-service (README, question 23).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public void publish(Payment payment) {
        String topic = switch (payment.getStatus()) {
            case PENDING -> KafkaConfig.PAYMENT_PENDING_TOPIC;
            case COMPLETED -> KafkaConfig.PAYMENT_COMPLETED_TOPIC;
            case FAILED -> KafkaConfig.PAYMENT_FAILED_TOPIC;
        };
        String json;
        try {
            json = objectMapper.writeValueAsString(PaymentEvent.of(payment));
        } catch (JsonProcessingException e) {
            log.error("Could not serialize payment {} for {}", payment.getId(), topic, e);
            return;
        }
        try {
            kafkaTemplate.send(topic, String.valueOf(payment.getAuctionId()), json).whenComplete((result, error) -> {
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
