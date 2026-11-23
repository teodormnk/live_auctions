# listing-service

Auction CRUD and lifecycle (SCHEDULED → ACTIVE → ENDED). Port **8082**.

## Run locally

```bash
docker compose -f listing-service/docker-compose.local.yml up -d     # Postgres on 5433
cd listing-service && mvn spring-boot:run                             # profile `local`
```

| Env var | Default (`local`) | Meaning |
|---|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | `jdbc:postgresql://localhost:5433/listing_db`, `listing` / `listing` | Database |
| `EVENTS_PUBLISHER` | `log` (`kafka` in the `docker` profile) | `log` = events printed as JSON; `kafka` = sent to Kafka |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` (`kafka:9092` in `docker`) | Kafka broker (only with `kafka`) |
| `EUREKA_ENABLED` / `EUREKA_URL` | `true` / `http://localhost:8761/eureka` | Service discovery |

For Kafka locally: `docker compose -f listing-service/docker-compose.local.yml --profile kafka up -d`,
then run with `EVENTS_PUBLISHER=kafka`. The compose file shows how to read a topic from the console.

## REST API

Until auth-service exists, the caller is read from the headers `X-User-Id` and `X-User-Role`
(`BUYER`, `SELLER`, `ADMIN`).

| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/auctions` | SELLER only. Times are ISO-8601 UTC, e.g. `2026-11-02T15:00:00Z`. |
| `GET` | `/api/auctions/{id}` | Used by bidding-service: `status`, `endTime`, `currentPrice`, `minIncrement`, `sellerId`. |
| `GET` | `/api/auctions?status=ACTIVE` | `status` is optional. |
| `PATCH` | `/api/auctions/{id}/cancel` | Seller while SCHEDULED; ADMIN also while ACTIVE. |

Errors are JSON: `{timestamp, status, error, message, path, fieldErrors}` with 400 / 403 / 404 / 409.

## Events (Kafka)

listing-service publishes to two topics, which it creates on startup if they don't exist
(3 partitions, 1 replica):

| Topic | Key | Value (JSON string) |
|---|---|---|
| `auction.activated` | auction id, e.g. `"12"` | `{auctionId, sellerId, title, startPrice, endTime, timestamp}` |
| `auction.ended` | auction id | `{auctionId, sellerId, title, outcome, winnerId, finalPrice, timestamp}` |

- The key is the auction id, so all events of one auction go to the same partition and arrive in order.
- The value is plain JSON with ISO-8601 UTC dates, and there are **no type headers**. A consumer
  just needs a class with the same fields.
- Each consumer service reads with its **own consumer group** (e.g. `notification-service`), so every
  service gets every event. Unlike RabbitMQ, messages sent before a consumer starts are not lost:
  Kafka keeps them, and a new group can read from the beginning (`auto-offset-reset: earliest`).

Consumer example (Spring Kafka):

```yaml
spring.kafka:
  bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}
  consumer:
    group-id: notification-service
    auto-offset-reset: earliest
    key-deserializer: org.apache.kafka.common.serialization.StringDeserializer
    value-deserializer: org.apache.kafka.common.serialization.StringDeserializer
```

```java
@Bean RecordMessageConverter jsonConverter() { return new StringJsonMessageConverter(); }  // String -> your record

@KafkaListener(topics = "auction.ended")
void onAuctionEnded(AuctionEnded event) { ... }   // AuctionEnded = your own record with the same fields
```

`outcome` is `SOLD` or `NO_WINNER`. For `NO_WINNER`, `winnerId` and `finalPrice` are `null`
(no bids, or the highest bid was below the reserve price).

Example `auction.ended`:

```json
{"auctionId":1,"sellerId":7,"title":"Vintage watch","outcome":"SOLD","winnerId":12,"finalPrice":180.00,"timestamp":"2026-11-02T15:17:15.175Z"}
```

Each event is published once per transition, even with several listing-service instances, because only
the instance whose conditional UPDATE changes the row publishes. There is no outbox: if Kafka is
down, the event is lost and logged with its full content (after about 10 s; the scheduler is not
blocked meanwhile). Kafka delivers *at least once*, so consumers must be idempotent per `auctionId`
(e.g. payment-service must not charge twice for the same auction).

## What listing-service needs from bidding-service

`GET /bids/{auctionId}/highest` (README §4.2) → `{bidderId, amount}` for the highest valid bid,
or **404** when there are no bids. Until that exists, `StubBiddingClient` reports "no bids", so every
auction ends with `NO_WINNER`.
