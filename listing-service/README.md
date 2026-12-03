# listing-service

Auctions and their lifecycle (SCHEDULED → ACTIVE → ENDED). Ports: **8082** HTTP (GraphQL API and
`/actuator/health`), **9082** gRPC.

## Run locally

```bash
docker compose -f listing-service/docker-compose.local.yml up -d     # Postgres on 5433
mvn -pl contracts install                                             # once, and after every .proto change
cd listing-service && mvn spring-boot:run                             # profile `local`
```

`mvn -pl contracts install` generates the gRPC classes and puts them in your local Maven repository.
In IntelliJ, run it from the terminal or from the Maven tool window (`contracts` → Lifecycle →
`install`), then reload the Maven project. IntelliJ's own build doesn't run the `.proto` generator.
To build or test from the repo root, use `-am`, which builds `contracts` first:
`mvn -pl listing-service -am test`.

## Tests

| Command (from the repo root) | Runs | Needs |
|---|---|---|
| `mvn -pl listing-service -am test` | **Unit tests** (`*Test`: JUnit + Mockito, repositories mocked), about 10 s, then the coverage report and check | Nothing (no database, no Docker) |
| `mvn -pl listing-service -am verify` | The unit tests, then the **integration tests** (`*IT`: real PostgreSQL and Kafka via Testcontainers, GraphQL, gRPC, concurrency) | Docker |

**Coverage** (JaCoCo, unit tests only): `mvn test` writes `listing-service/target/site/jacoco/index.html`
and **fails the build if the service layer** (`AuctionService`, `AuctionLifecycleService`,
`AuctionValidator`) **has less than 60% line coverage**. The integration tests don't count towards it.

| Env var | Default (`local`) | Meaning |
|---|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | `jdbc:postgresql://localhost:5433/listing_db`, `listing` / `listing` | Database |
| `EVENTS_PUBLISHER` | `log` (`kafka` in the `docker` profile) | `log` = events printed as JSON; `kafka` = sent to Kafka |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` (`kafka:9092` in `docker`) | Kafka broker (only with `kafka`) |
| `EUREKA_ENABLED` / `EUREKA_URL` | `true` / `http://localhost:8761/eureka` | Service discovery |

For Kafka locally: `docker compose -f listing-service/docker-compose.local.yml --profile kafka up -d`,
then run with `EVENTS_PUBLISHER=kafka`. The compose file shows how to read a topic from the console.

## GraphQL API

There is no REST API. Clients send GraphQL to **`POST /api/auctions/graphql`**. That path is under
the Gateway's existing `/api/auctions/**` route, so it is reachable (with a JWT) at
`http://localhost:8080/api/auctions/graphql`. The schema, with comments, is in
`src/main/resources/graphql/auction.graphqls`:

```graphql
type Query    { auction(id: ID!): Auction    auctions(status: AuctionStatus): [Auction!]! }
type Mutation { createAuction(input: CreateAuctionInput!): Auction!    cancelAuction(id: ID!): Auction! }
```

- **Caller:** the Gateway validates the JWT and sets the `X-User-Id` and `X-User-Role` headers
  (`BUYER`, `SELLER`, `ADMIN`). Mutations need them; queries don't.
- **Types:** ids are `ID` (strings in JSON, e.g. `"12"`). Money is the `BigDecimal` scalar (JSON number).
  Times are the `DateTime` scalar, an ISO-8601 string such as `"2030-01-01T10:00:00Z"`.
- **Errors:** always HTTP 200 with an `errors` list. `extensions.classification` is `BAD_REQUEST`,
  `UNAUTHORIZED`, `FORBIDDEN`, `NOT_FOUND` or `CONFLICT`, and `extensions.fieldErrors` lists
  invalid fields as `{field: message}`. A request that doesn't match the schema at all (wrong type,
  missing required field, unknown enum value) gets graphql-java's `ValidationError` instead.
- **Trying it:** with the `local` profile there is an in-browser editor at
  http://localhost:8082/api/auctions/graphiql. The Postman collection's `Listings` folder runs everything
  through the Gateway (`http://localhost:8080`) with real JWTs; its `0. Setup` folder creates the test users.

```bash
curl -s localhost:8082/api/auctions/graphql -H 'Content-Type: application/json' \
  -d '{"query": "{ auctions(status: ACTIVE) { id title endTime currentPrice } }"}'
```

`/actuator/health` is still served over plain HTTP. It is a monitoring endpoint for the Docker
healthcheck, not part of the API.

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

listing-service also **reads `bid.placed`**, published by bidding-service, with consumer group
`listing-service`. Each bid raises the auction's `currentPrice` while it is `ACTIVE`, so the GraphQL
API shows the price move during the auction.
- The update only goes **up**. A duplicate bid, an older bid delivered late, or a bid arriving after
  the auction closed changes nothing.
- A message that can't be read is logged and skipped, so it doesn't block the ones behind it.
- When the auction ends, the final price comes from bidding-service's `GetHighestBid`, not from
  `currentPrice`, in case the last `bid.placed` hasn't arrived yet.

Both directions are on only with `EVENTS_PUBLISHER=kafka`, which is the default in the `docker` profile.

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

## gRPC (service to service)

The contracts are in the shared module [`contracts/`](../contracts), which explains how to use them
from another service.

**Served by listing-service: `ListingService.GetAuction`**, gRPC port **9082** (`listing-service:9082`
in Docker). It returns `{auctionId, sellerId, status, startPrice, reservePrice, minIncrement,
startTime, endTime, currentPrice}`, or status `NOT_FOUND`. bidding-service uses it to validate a bid.
Server reflection is on, so Postman's gRPC client and `grpcurl` can list the methods without the
`.proto` file.

**Called by listing-service: `BiddingService.GetHighestBid`**, when an auction ends. It expects
`{found, bidderId, amount}`; `found = false` means nobody bid.

| Env var | Default | Meaning |
|---|---|---|
| `BIDDING_CLIENT` | `stub` | `stub` = nobody ever bid (every auction ends `NO_WINNER`); `grpc` = ask bidding-service; `feign` = temporary REST call to `GET /api/bids/{id}/highest` (what `docker-compose.yml` uses until bidding-service serves gRPC) |
| `BIDDING_GRPC_ADDRESS` | `static://localhost:9083` (`static://bidding-service:9083` in `docker`) | Where bidding-service's gRPC server is |

Switch `BIDDING_CLIENT` to `grpc` once bidding-service serves `GetHighestBid`. If the call fails
(bidding-service down, or no answer within 3 s), the auction stays `ACTIVE` and is retried every
second, so it closes as soon as bidding-service is back.
