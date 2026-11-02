package com.auction.notification.messaging;

import com.auction.notification.NotificationService;
import com.auction.notification.NotificationType;
import com.auction.notification.config.NotificationWebSocketHandler;
import com.auction.notification.dto.AuctionEndedEvent;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class RabbitMQListener {

    private final NotificationService notificationService;
    private final NotificationWebSocketHandler webSocketHandler;

    public RabbitMQListener(NotificationService notificationService, NotificationWebSocketHandler webSocketHandler) {
        this.notificationService = notificationService;
        this.webSocketHandler = webSocketHandler;
    }

    @RabbitListener(queues = "notification.auction.ended")
    public void handleAuctionEnded(AuctionEndedEvent event) {
        if (event.getWinnerId() != null) {
            String message = String.format("Felicitări! Ai câștigat licitația %s cu suma de %s",
                    event.getAuctionId(), event.getFinalPrice());

            // 1. Salvează în baza de date
            notificationService.createNotification(event.getWinnerId(), NotificationType.AUCTION_WON, message);

            // 2. Trimite notificarea în timp real către Postman
            webSocketHandler.broadcastNotification("Către " + event.getWinnerId() + ": " + message);
        }
    }
}