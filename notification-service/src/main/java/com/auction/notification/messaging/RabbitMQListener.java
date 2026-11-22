package com.auction.notification.messaging;

import com.auction.notification.NotificationService;
import com.auction.notification.NotificationType;
import com.auction.notification.config.NotificationWebSocketHandler;
import com.auction.notification.dto.AuctionEndedEvent;
import com.auction.notification.dto.BidderOutbidEvent;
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
            String winnerMessage = String.format("Felicitări! Ai câștigat licitația %s cu suma de %s",
                    event.getAuctionId(), event.getFinalPrice());

            notificationService.createNotification(event.getWinnerId(), NotificationType.AUCTION_WON, winnerMessage);
            webSocketHandler.broadcastNotification("Către " + event.getWinnerId() + ": " + winnerMessage);

            if (event.getSellerId() != null) {
                String sellerMessage = String.format("Licitația %s s-a încheiat. Câștigător: %s, Preț final: %s",
                        event.getAuctionId(), event.getWinnerId(), event.getFinalPrice());
                notificationService.createNotification(event.getSellerId(), NotificationType.AUCTION_WON, sellerMessage);
                webSocketHandler.broadcastNotification("Către " + event.getSellerId() + ": " + sellerMessage);
            }
        } else {
            if (event.getSellerId() != null) {
                String noWinnerMessage = String.format("Licitația %s s-a încheiat fără câștigător.", event.getAuctionId());
                notificationService.createNotification(event.getSellerId(), NotificationType.AUCTION_WON, noWinnerMessage);
                webSocketHandler.broadcastNotification("Către " + event.getSellerId() + ": " + noWinnerMessage);
            }
        }
    }

    @RabbitListener(queues = "notification.bidder.outbid")
    public void handleBidderOutbid(BidderOutbidEvent event) {
        String message = String.format("Ai fost depășit la licitația %s. Noua sumă este %s",
                event.auctionId(), event.newAmount());
        notificationService.createNotification(String.valueOf(event.bidderId()), NotificationType.OUTBID, message);
        webSocketHandler.broadcastNotification("Către " + event.bidderId() + ": " + message);
    }
}