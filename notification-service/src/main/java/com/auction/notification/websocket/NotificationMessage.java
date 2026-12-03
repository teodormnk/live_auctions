package com.auction.notification.websocket;

import java.time.Instant;
import java.util.UUID;

import com.auction.notification.Notification;
import com.auction.notification.NotificationType;

/** What a WebSocket client receives: the same fields as the GraphQL Notification type. */
public record NotificationMessage(UUID id, NotificationType type, Long auctionId, String message, boolean read,
                                  Instant createdAt) {

    public static NotificationMessage from(Notification n) {
        return new NotificationMessage(n.getId(), n.getType(), n.getAuctionId(), n.getMessage(), n.isRead(),
                n.getCreatedAt());
    }
}
