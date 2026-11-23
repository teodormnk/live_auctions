package com.auction.listing.events;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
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
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import com.auction.listing.TestcontainersConfiguration;
import com.auction.listing.auction.AuctionOutcome;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/** The real Kafka publisher against a real broker: topic, key and JSON body as consumers see them. */
@Testcontainers
@SpringBootTest(properties = {"listing.scheduler.enabled=false", "listing.events.publisher=kafka",
        "eureka.client.enabled=false", "spring.grpc.server.port=0"})
@Import(TestcontainersConfiguration.class)
class KafkaAuctionEventPublisherIntegrationTest {

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.9.1");

    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");

    @Autowired
    AuctionEventPublisher publisher;

    @Autowired
    ObjectMapper objectMapper;

    @Test
    void usesTheKafkaPublisher() {
        assertThat(publisher).isInstanceOf(KafkaAuctionEventPublisher.class);
    }

    @Test
    void publishesAuctionActivated() throws Exception {
        publisher.publish(new AuctionActivated(11L, 7L, "Vintage watch", new BigDecimal("100.00"),
                NOW.plusSeconds(600), NOW));

        ConsumerRecord<String, String> record = readOne(KafkaConfig.AUCTION_ACTIVATED_TOPIC, "11");
        JsonNode json = objectMapper.readTree(record.value());
        assertThat(json.get("auctionId").asLong()).isEqualTo(11L);
        assertThat(json.get("sellerId").asLong()).isEqualTo(7L);
        assertThat(json.get("endTime").asText()).isEqualTo("2030-01-01T10:10:00Z");
        assertThat(json.get("timestamp").asText()).isEqualTo("2030-01-01T10:00:00Z");
    }

    @Test
    void publishesAuctionEnded() throws Exception {
        publisher.publish(new AuctionEnded(12L, 7L, "Vintage watch", AuctionOutcome.SOLD, 42L,
                new BigDecimal("180.00"), NOW));

        ConsumerRecord<String, String> record = readOne(KafkaConfig.AUCTION_ENDED_TOPIC, "12");
        JsonNode json = objectMapper.readTree(record.value());
        assertThat(json.get("outcome").asText()).isEqualTo("SOLD");
        assertThat(json.get("winnerId").asLong()).isEqualTo(42L);
        assertThat(json.get("finalPrice").decimalValue()).isEqualByComparingTo("180.00");
        // No Java class names in headers: consumers only depend on the JSON fields
        assertThat(record.headers().toArray()).isEmpty();
    }

    /** Reads the topic from the beginning until the message with this key shows up (max 15 s). */
    private ConsumerRecord<String, String> readOne(String topic, String key) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        try (var consumer = new KafkaConsumer<>(config, new StringDeserializer(), new StringDeserializer())) {
            consumer.subscribe(List.of(topic));
            List<ConsumerRecord<String, String>> found = new ArrayList<>();
            long deadline = System.currentTimeMillis() + 15_000;
            while (found.isEmpty() && System.currentTimeMillis() < deadline) {
                consumer.poll(Duration.ofMillis(500)).forEach(r -> {
                    if (key.equals(r.key())) {
                        found.add(r);
                    }
                });
            }
            assertThat(found).as("message with key %s on %s", key, topic).hasSize(1);
            return found.get(0);
        }
    }
}
