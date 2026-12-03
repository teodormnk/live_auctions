package com.auction.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.kafka.core.KafkaTemplate;

import com.auction.payment.events.KafkaConfig;
import com.auction.payment.payment.Payment;
import com.auction.payment.payment.PaymentStatus;

/** auction.ended in, GraphQL payment, payment.* events out: the whole flow with real Kafka and Postgres. */
class PaymentFlowIntegrationTest extends AbstractIntegrationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(30);
    private static final String PAY = """
            mutation($auctionId: ID!, $decline: Boolean) {
              payForAuction(auctionId: $auctionId, simulateDecline: $decline) {
                auctionId status provider providerRef failureReason amount currency
              }
            }""";

    @Autowired
    KafkaTemplate<String, String> kafka;

    @Test
    void soldAuctionCreatesOnePendingPaymentAndPublishesIt() {
        try (KafkaConsumer<String, String> consumer = consumer(KafkaConfig.PAYMENT_PENDING_TOPIC)) {
            sendSold(100L);
            sendSold(100L);   // redelivered

            Payment payment = awaitPayment(100L);
            assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
            assertThat(payment.getPayerId()).isEqualTo(42L);
            assertThat(payment.getAmount()).isEqualByComparingTo("180.00");

            ConsumerRecord<String, String> record = readOne(consumer, "100");
            assertThat(record.value()).contains("\"status\":\"PENDING\"").contains("\"payerId\":42");
            assertThat(repository.count()).isEqualTo(1);
        }
    }

    @Test
    void auctionWithoutWinnerCreatesNoPayment() throws Exception {
        kafka.send(KafkaConfig.AUCTION_ENDED_TOPIC, "101", """
                {"auctionId":101,"sellerId":7,"title":"Ceas","outcome":"NO_WINNER","winnerId":null,
                 "finalPrice":null,"timestamp":"2030-01-01T10:00:00Z"}""").get();
        sendSold(102L);   // processed after 101 only if on the same partition, so just wait for it

        awaitPayment(102L);
        assertThat(repository.findByAuctionId(101L)).isEmpty();
    }

    @Test
    void winnerPaysOverGraphQlAndPaymentCompletedIsPublished() {
        try (KafkaConsumer<String, String> consumer = consumer(KafkaConfig.PAYMENT_COMPLETED_TOPIC)) {
            sendSold(103L);
            awaitPayment(103L);

            var response = graphQl(42L, "BUYER").document(PAY).variable("auctionId", "103").execute();
            response.path("payForAuction.status").entity(String.class).isEqualTo("COMPLETED");
            response.path("payForAuction.provider").entity(String.class).isEqualTo("SIMULATED");
            response.path("payForAuction.currency").entity(String.class).isEqualTo("ron");

            assertThat(readOne(consumer, "103").value()).contains("\"status\":\"COMPLETED\"");

            // Paying twice is refused
            graphQl(42L, "BUYER").document(PAY).variable("auctionId", "103").execute()
                    .errors().expect(e -> "CONFLICT".equals(e.getErrorType().toString()));
        }
    }

    @Test
    void declinedPaymentIsFailedAndPublished() {
        try (KafkaConsumer<String, String> consumer = consumer(KafkaConfig.PAYMENT_FAILED_TOPIC)) {
            sendSold(104L);
            awaitPayment(104L);

            graphQl(42L, "BUYER").document(PAY).variable("auctionId", "104").variable("decline", true).execute()
                    .path("payForAuction.status").entity(String.class).isEqualTo("FAILED");

            assertThat(readOne(consumer, "104").value()).contains("\"status\":\"FAILED\"").contains("declined");
        }
    }

    @Test
    void onlyTheWinnerCanPayAndOnlyParticipantsCanSee() {
        sendSold(105L);
        awaitPayment(105L);

        graphQl(7L, "SELLER").document(PAY).variable("auctionId", "105").execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.FORBIDDEN);
        graphQl(99L, "BUYER").document("query { payment(auctionId: \"105\") { status } }").execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.NOT_FOUND);
        graphQl(7L, "SELLER").document("query { payment(auctionId: \"105\") { status payerId } }").execute()
                .path("payment.payerId").entity(String.class).isEqualTo("42");
        graphQl(7L, "SELLER").document("{ myPayments { auctionId } }").execute()
                .path("myPayments[*].auctionId").entityList(String.class).contains("105");
        graphQl(null, null).document("{ myPayments { auctionId } }").execute()
                .errors().expect(e -> e.getErrorType() == ErrorType.UNAUTHORIZED);
    }

    private void sendSold(Long auctionId) {
        kafka.send(KafkaConfig.AUCTION_ENDED_TOPIC, String.valueOf(auctionId), """
                {"auctionId":%d,"sellerId":7,"title":"Ceas","outcome":"SOLD","winnerId":42,
                 "finalPrice":180.00,"timestamp":"2030-01-01T10:00:00Z"}""".formatted(auctionId));
    }

    private Payment awaitPayment(Long auctionId) {
        await().atMost(TIMEOUT).until(() -> repository.findByAuctionId(auctionId).isPresent());
        return repository.findByAuctionId(auctionId).orElseThrow();
    }

    private static KafkaConsumer<String, String> consumer(String topic) {
        KafkaConsumer<String, String> consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"),
                new StringDeserializer(), new StringDeserializer());
        consumer.subscribe(List.of(topic));
        return consumer;
    }

    /** The first record with this key (other tests may have published on the same topic). */
    private static ConsumerRecord<String, String> readOne(KafkaConsumer<String, String> consumer, String key) {
        List<ConsumerRecord<String, String>> found = new ArrayList<>();
        await().atMost(TIMEOUT).until(() -> {
            consumer.poll(Duration.ofMillis(500)).forEach(r -> {
                if (key.equals(r.key())) {
                    found.add(r);
                }
            });
            return !found.isEmpty();
        });
        return found.getFirst();
    }
}
