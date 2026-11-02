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
| `EVENTS_PUBLISHER` | `log` | `log` = events printed as JSON; `rabbit` = sent to RabbitMQ |
| `RABBITMQ_HOST` / `RABBITMQ_PORT` / `RABBITMQ_USERNAME` / `RABBITMQ_PASSWORD` | `localhost` / `5672` / `guest` / `guest` | Broker (only with `rabbit`) |
| `EUREKA_ENABLED` / `EUREKA_URL` | `false` / `http://localhost:8761/eureka` | Service discovery |

For RabbitMQ locally: `docker compose -f listing-service/docker-compose.local.yml --profile rabbit up -d`,
then run with `EVENTS_PUBLISHER=rabbit`. The management UI is at http://localhost:15672 (guest / guest).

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

## Events (RabbitMQ)

listing-service publishes to the **topic exchange `auction.events`** (durable). It does not create
queues: each consumer declares its own durable queue and binds it with the routing keys it needs.
Messages sent before a consumer's queue exists are dropped.

Body is JSON (`content_type: application/json`), dates are ISO-8601 UTC strings, and the
`__TypeId__` header holds the event name. With `@RabbitListener`, Spring maps the body to the
listener method's parameter type, so a consumer can use its own record with the same fields.

| Routing key | `__TypeId__` | Payload |
|---|---|---|
| `auction.activated` | `AuctionActivated` | `{auctionId, sellerId, title, startPrice, endTime, timestamp}` |
| `auction.ended` | `AuctionEnded` | `{auctionId, sellerId, title, outcome, winnerId, finalPrice, timestamp}` |

`outcome` is `SOLD` or `NO_WINNER`. For `NO_WINNER`, `winnerId` and `finalPrice` are `null`
(no bids, or the highest bid was below the reserve price).

Example `auction.ended`:

```json
{"auctionId":1,"sellerId":7,"title":"Vintage watch","outcome":"SOLD","winnerId":12,"finalPrice":180.00,"timestamp":"2026-11-02T15:17:15.175Z"}
```

Each event is published once per transition, even with several listing-service instances, because only
the instance whose conditional UPDATE changes the row publishes. There is no outbox: if the broker is
down, the event is lost and logged with its full content. Consumers should still be idempotent
per `auctionId` (e.g. payment-service).

## What listing-service needs from bidding-service

`GET /bids/{auctionId}/highest` (README §4.2) → `{bidderId, amount}` for the highest valid bid,
or **404** when there are no bids. Until that exists, `StubBiddingClient` reports "no bids", so every
auction ends with `NO_WINNER`.
