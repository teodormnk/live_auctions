# bidding-service

Bid placement and the highest-valid-bid endpoint, port **8083**.

## Run locally

```bash
docker compose -f bidding-service/docker-compose.local.yml up -d
cd bidding-service && mvn spring-boot:run
```

For RabbitMQ:

```bash
docker compose -f bidding-service/docker-compose.local.yml --profile rabbit up -d
cd bidding-service && EVENTS_PUBLISHER=rabbit mvn spring-boot:run
```

Defaults use `X-User-Id` and `X-User-Role` headers until auth-service is integrated.

| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/bids` | BUYER only; body: `{auctionId, amount}` |
| `GET` | `/api/bids/{auctionId}/highest` | 404 if no valid bid exists |

Each bid uses the listing auction snapshot plus a PostgreSQL row lock on `auction_state`.
The server clock is authoritative; seller bids and bids below the minimum increment are rejected.

## Events

Publishes `bid.placed` and `bidder.outbid` on exchange `auction.events`.
Consumes `auction.ended` to mark its auction state as ended.
