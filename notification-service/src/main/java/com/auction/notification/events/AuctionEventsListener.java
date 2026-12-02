package com.auction.notification.events;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.auction.notification.NotificationService;
import com.auction.notification.NotificationType;
import com.auction.notification.listing.ListingClient;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;

/**
 * Turns Kafka events into notifications. Each notification has a dedup key built from the event,
 * so a redelivered message (Kafka is at-least-once) doesn't notify twice.
 */
@Component
@RequiredArgsConstructor
public class AuctionEventsListener {

    private final NotificationService notifications;
    private final ListingClient listing;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = KafkaConfig.AUCTION_ACTIVATED_TOPIC)
    public void onAuctionActivated(String json) throws JsonProcessingException {
        AuctionActivated event = objectMapper.readValue(json, AuctionActivated.class);
        notifications.notify(event.sellerId(), NotificationType.AUCTION_STARTED, event.auctionId(),
                "Licitația %s a pornit și se încheie la %s.".formatted(name(event.auctionId(), event.title()),
                        event.endTime()),
                "AUCTION_STARTED:" + event.auctionId());
    }

    @KafkaListener(topics = KafkaConfig.AUCTION_ENDED_TOPIC)
    public void onAuctionEnded(String json) throws JsonProcessingException {
        AuctionEnded event = objectMapper.readValue(json, AuctionEnded.class);
        String name = name(event.auctionId(), event.title());

        if (event.sold()) {
            notifications.notify(event.winnerId(), NotificationType.AUCTION_WON, event.auctionId(),
                    "Felicitări! Ai câștigat licitația %s cu suma de %s.".formatted(name, money(event.finalPrice())),
                    "AUCTION_WON:" + event.auctionId());
            notifications.notify(event.sellerId(), NotificationType.AUCTION_SOLD, event.auctionId(),
                    "Licitația %s s-a încheiat: vândut utilizatorului %d pentru %s."
                            .formatted(name, event.winnerId(), money(event.finalPrice())),
                    "AUCTION_SOLD:" + event.auctionId());
        } else {
            notifications.notify(event.sellerId(), NotificationType.AUCTION_NO_WINNER, event.auctionId(),
                    "Licitația %s s-a încheiat fără câștigător.".formatted(name),
                    "AUCTION_NO_WINNER:" + event.auctionId());
        }
    }

    @KafkaListener(topics = KafkaConfig.BIDDER_OUTBID_TOPIC)
    public void onBidderOutbid(String json) throws JsonProcessingException {
        BidderOutbid event = objectMapper.readValue(json, BidderOutbid.class);
        notifications.notify(event.bidderId(), NotificationType.OUTBID, event.auctionId(),
                "Ai fost depășit la licitația #%d. Noua ofertă este %s.".formatted(event.auctionId(),
                        money(event.newAmount())),
                "OUTBID:%d:%d:%d:%s".formatted(event.auctionId(), event.bidderId(), event.newBidderId(),
                        money(event.newAmount())));
    }

    /** The event has no seller, so we ask listing-service over gRPC; if it can't answer we skip. */
    @KafkaListener(topics = KafkaConfig.BID_PLACED_TOPIC)
    public void onBidPlaced(String json) throws JsonProcessingException {
        BidPlaced event = objectMapper.readValue(json, BidPlaced.class);
        listing.findSellerId(event.auctionId()).ifPresent(sellerId ->
                notifications.notify(sellerId, NotificationType.NEW_BID, event.auctionId(),
                        "Ofertă nouă de %s la licitația ta #%d.".formatted(money(event.amount()), event.auctionId()),
                        "NEW_BID:%d:%d:%s".formatted(event.auctionId(), event.bidderId(), money(event.amount()))));
    }

    @KafkaListener(topics = KafkaConfig.PAYMENT_PENDING_TOPIC)
    public void onPaymentPending(String json) throws JsonProcessingException {
        PaymentEvent event = objectMapper.readValue(json, PaymentEvent.class);
        String amount = money(event.amount()) + " " + currency(event);
        notifications.notify(event.payerId(), NotificationType.PAYMENT_PENDING, event.auctionId(),
                "Ai de plătit %s pentru licitația #%d.".formatted(amount, event.auctionId()),
                "PAYMENT_PENDING:%d:payer".formatted(event.auctionId()));
        notifications.notify(event.sellerId(), NotificationType.PAYMENT_PENDING, event.auctionId(),
                "Se așteaptă plata de %s de la câștigătorul licitației #%d.".formatted(amount, event.auctionId()),
                "PAYMENT_PENDING:%d:seller".formatted(event.auctionId()));
    }

    @KafkaListener(topics = KafkaConfig.PAYMENT_COMPLETED_TOPIC)
    public void onPaymentCompleted(String json) throws JsonProcessingException {
        PaymentEvent event = objectMapper.readValue(json, PaymentEvent.class);
        String amount = money(event.amount()) + " " + currency(event);
        notifications.notify(event.payerId(), NotificationType.PAYMENT_COMPLETED, event.auctionId(),
                "Plata de %s pentru licitația #%d a fost confirmată.".formatted(amount, event.auctionId()),
                "PAYMENT_COMPLETED:%d:payer".formatted(event.auctionId()));
        notifications.notify(event.sellerId(), NotificationType.PAYMENT_COMPLETED, event.auctionId(),
                "Ai primit plata de %s pentru licitația #%d. Poți expedia coletul.".formatted(amount, event.auctionId()),
                "PAYMENT_COMPLETED:%d:seller".formatted(event.auctionId()));
    }

    /** A payment can fail several times (the winner retries), so the key includes the event time. */
    @KafkaListener(topics = KafkaConfig.PAYMENT_FAILED_TOPIC)
    public void onPaymentFailed(String json) throws JsonProcessingException {
        PaymentEvent event = objectMapper.readValue(json, PaymentEvent.class);
        notifications.notify(event.payerId(), NotificationType.PAYMENT_FAILED, event.auctionId(),
                "Plata pentru licitația #%d a eșuat: %s Poți încerca din nou.".formatted(event.auctionId(),
                        event.failureReason() == null ? "" : event.failureReason()),
                "PAYMENT_FAILED:%d:%s".formatted(event.auctionId(), event.timestamp()));
    }

    private static String currency(PaymentEvent event) {
        return event.currency() == null ? "" : event.currency().toUpperCase();
    }

    private static String name(Long auctionId, String title) {
        return title == null ? "#" + auctionId : "„%s” (#%d)".formatted(title, auctionId);
    }

    // 180.00 and 180 are the same amount: one dedup key, one way of showing it
    private static String money(BigDecimal amount) {
        return amount == null ? "?" : amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
