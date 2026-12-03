# bidding-service

Bid placement and highest-bid lookup, HTTP port **8083**, gRPC port **9083**.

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

## GraphQL API

The client API is also available at `POST /api/bids/graphql` (through the Gateway:
`http://localhost:8080/api/bids/graphql`). In the `local` profile, GraphiQL is available at
`http://localhost:8083/api/bids/graphiql`.

```graphql
type Query {
    highestBid(auctionId: ID!): HighestBid!
}

type Mutation {
    placeBid(input: PlaceBidInput!): Bid!
}
```

`placeBid` requires a BUYER identity from the Gateway. The existing REST endpoints remain
available for compatibility.

## gRPC

`BiddingService.GetHighestBid` is served on port **9083** for listing-service. The service calls
`ListingService.GetAuction` on port **9082** to validate bids. Configure the listing address with
`LISTING_GRPC_ADDRESS` (defaults to `static://localhost:9082`).

| Method | Path | Notes |
|---|---|---|
| `POST` | `/api/bids` | BUYER only; body: `{auctionId, amount}` |
| `GET` | `/api/bids/{auctionId}/highest` | 404 if no valid bid exists |

Each bid uses the listing auction snapshot plus a PostgreSQL row lock on `auction_state`.
The server clock is authoritative; seller bids and bids below the minimum increment are rejected.

## Events

Publishes `bid.placed` and `bidder.outbid` on exchange `auction.events`.
Consumes `auction.ended` to mark its auction state as ended.
