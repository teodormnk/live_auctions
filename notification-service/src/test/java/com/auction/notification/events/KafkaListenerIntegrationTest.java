package com.auction.notification.events;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;

import com.auction.notification.AbstractIntegrationTest;
import com.auction.notification.Notification;
import com.auction.notification.NotificationType;

/** Sends the same JSON strings the producers send and checks what ends up in the database. */
class KafkaListenerIntegrationTest extends AbstractIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Test
    void auctionEndedCreatesNotificationsOnceEvenIfDeliveredTwice() {
        String json = """
                {"auctionId":12,"sellerId":7,"title":"Ceas","outcome":"SOLD","winnerId":42,
                 "finalPrice":180.00,"timestamp":"2030-01-01T10:00:00Z"}""";

        kafka.send(KafkaConfig.AUCTION_ENDED_TOPIC, "12", json);
        kafka.send(KafkaConfig.AUCTION_ENDED_TOPIC, "12", json);

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(repository.findAll())
                .extracting(Notification::getUserId, Notification::getType)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(42L, NotificationType.AUCTION_WON),
                        org.assertj.core.groups.Tuple.tuple(7L, NotificationType.AUCTION_SOLD)));
    }

    @Test
    void bidPlacedNotifiesTheSellerFromListingService() {
        when(listingClient.findSellerId(20L)).thenReturn(Optional.of(7L));

        kafka.send(KafkaConfig.BID_PLACED_TOPIC, "20", """
                {"auctionId":20,"bidderId":5,"amount":120,"timestamp":"2030-01-01T10:00:00Z"}""");

        await().atMost(TIMEOUT).untilAsserted(() -> {
            List<Notification> all = repository.findAll();
            assertThat(all).hasSize(1);
            assertThat(all.getFirst().getUserId()).isEqualTo(7L);
            assertThat(all.getFirst().getType()).isEqualTo(NotificationType.NEW_BID);
        });
    }

    @Test
    void aMalformedMessageDoesNotBlockTheNextOne() {
        kafka.send(KafkaConfig.BIDDER_OUTBID_TOPIC, "30", "not json");
        kafka.send(KafkaConfig.BIDDER_OUTBID_TOPIC, "30", """
                {"auctionId":30,"bidderId":5,"newBidderId":6,"newAmount":150}""");

        await().atMost(TIMEOUT).untilAsserted(() -> assertThat(repository.findAll())
                .extracting(Notification::getDedupKey)
                .containsExactly("OUTBID:30:5:6:150.00"));
    }
}
