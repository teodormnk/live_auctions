package com.auction.notification.messaging;

import com.auction.notification.NotificationService;
import com.auction.notification.NotificationType;
import com.auction.notification.config.NotificationWebSocketHandler;
import com.auction.notification.dto.AuctionEndedEvent;
import com.auction.notification.dto.BidderOutbidEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaNotificationListener {
    private final NotificationService notificationService;
    private final NotificationWebSocketHandler webSocketHandler;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = "auction.ended", groupId = "${spring.kafka.consumer.group-id}")
    public void handleAuctionEnded(String json) {
        AuctionEndedEvent event = read(json, AuctionEndedEvent.class);

        if (event.winnerId() != null) {
            String winnerMessage = String.format(
                    "Felicitări! Ai câștigat licitația %s cu suma de %s",
                    event.auctionId(), event.finalPrice());
            notify(event.winnerId(), NotificationType.AUCTION_WON, winnerMessage);

            if (event.sellerId() != null) {
                String sellerMessage = String.format(
                        "Licitația %s s-a încheiat. Câștigător: %s, Preț final: %s",
                        event.auctionId(), event.winnerId(), event.finalPrice());
                notify(event.sellerId(), NotificationType.AUCTION_WON, sellerMessage);
            }
        } else if (event.sellerId() != null) {
            String message = String.format(
                    "Licitația %s s-a încheiat fără câștigător.", event.auctionId());
            notify(event.sellerId(), NotificationType.AUCTION_WON, message);
        }
    }

    @KafkaListener(topics = "bidder.outbid", groupId = "${spring.kafka.consumer.group-id}")
    public void handleBidderOutbid(String json) {
        BidderOutbidEvent event = read(json, BidderOutbidEvent.class);
        String message = String.format(
                "Ai fost depășit la licitația %s. Noua sumă este %s",
                event.auctionId(), event.newAmount());
        notify(event.bidderId(), NotificationType.OUTBID, message);
    }

    private void notify(Long userId, NotificationType type, String message) {
        String id = userId.toString();
        notificationService.createNotification(id, type, message);
        webSocketHandler.broadcastNotification("Către " + id + ": " + message);
    }

    private <T> T read(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JsonProcessingException e) {
            log.error("Invalid Kafka event JSON: {}", json, e);
            throw new IllegalArgumentException("Invalid Kafka event JSON", e);
        }
    }
}