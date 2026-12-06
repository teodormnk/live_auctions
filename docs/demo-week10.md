# Demo checklist: Evaluation 2 (Week 10)

Everything below was run on the current `main` before the demo. Commands run from the repository root.

| # | Criterion | One-line proof |
|---|---|---|
| 1 | Separate databases | 5 domain services, 5 PostgreSQL containers, each holding only its own database; no foreign key or JPA relation crosses services |
| 2 | Docker | `docker compose up --build -d`: 13 containers healthy in about 40 s; every app waits for its DB with `condition: service_healthy` |
| 3 | API Gateway | Only the gateway (8080) is reachable for the API; the whole Postman collection (108 requests) runs through `http://localhost:8080` and passes |
| 4 | Unit tests | `mvn test`: BUILD SUCCESS, 111 tests in 6 services (most with mocks; 17 use Testcontainers, so Docker must be running); service-layer coverage 75–100% |

## 0. Before the demo

- Docker running, JDK 21+ and Maven installed.
- `cp .env.example .env` (only if there is no `.env` yet). Compose refuses to start without `ADMIN_USERNAME`,
  `ADMIN_EMAIL` and `ADMIN_PASSWORD`. With `STRIPE_SECRET_KEY` empty, payments are simulated.
- Postman: import `postman/Auction-Platform.postman_collection.json` and `postman/local.postman_environment.json`,
  and select the **Local** environment. Its `adminUsername` / `adminPassword` must match `.env`
  (they match `.env.example`).
- Build the images once beforehand (`docker compose build`). The first build downloads all dependencies and takes
  several minutes; afterwards `up --build` only rebuilds what changed.

## 1. Start everything with one command (criterion 2)

```bash
docker compose down -v          # clean state: removes containers AND all database volumes
docker compose up --build -d
docker compose ps               # wait until every container shows (healthy), about 40 s
```

**Show:**
- **Startup order.** In `docker-compose.yml`, every app has `depends_on: <its-db>: condition: service_healthy`
  (plus `discovery-server` / `kafka`), and every database has a `pg_isready` healthcheck. Postgres and Kafka start
  first, then Eureka, then the services, and the gateway last.
- **Dockerfiles.** Each service's Dockerfile has two stages: a Maven build stage that caches dependencies with
  `dependency:go-offline`, then a JRE-only runtime image `eclipse-temurin:21-jre-jammy`. `listing-service/Dockerfile`
  also runs as a non-root user (`USER app`).
- **Discovery.** Eureka at http://localhost:8761 lists API-GATEWAY, AUTH-, BIDDING-, LISTING-, NOTIFICATION- and
  PAYMENT-SERVICE.

**Before calling the API**, wait until the gateway can reach every service. Right after a cold start, its
load-balancer cache can answer `503` for a few seconds, even when all containers are healthy:

```bash
until curl -s -o /dev/null -w '%{http_code}' localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' -d '{"username":"x","password":"y"}' | grep -q 401; do sleep 2; done
sleep 20   # let the gateway refresh its view of the other services too
```

## 2. Separate databases (criterion 1)

```bash
for db in postgres:listing auth-db:auth bidding-db:bidding notification-db:notification payment-db:payment; do
  c=${db%%:*}; u=${db##*:}
  echo "$c: $(docker compose exec -T $c psql -U $u -d postgres -Atc \
    "select string_agg(datname, ',') from pg_database where not datistemplate and datname <> 'postgres'")"
done
```

Expected: each container holds exactly one database (`listing_db`, `auth_db`, `bidding_db`, `notification_db`,
`payment_db`). Each app's `DB_URL` in `docker-compose.yml` points at its own container.

**No links between databases:**
```bash
grep -rniE "references|foreign key" --include=*.sql . ; grep -rnE "@(ManyToOne|OneToMany|OneToOne|ManyToMany|JoinColumn)" --include=*.java .
```
Both print nothing. Services refer to each other only by logical ids (`seller_id`, `winner_id`, `auction_id`,
`payer_id`, `user_id`), and they exchange data over gRPC and Kafka, never through another service's database.

## 3. API Gateway and perimeter security (criterion 3)

```bash
docker compose ps --format '{{.Service}}  {{.Ports}}' | grep -- '->'      # only api-gateway, discovery-server, kafka
curl -s localhost:8080/actuator/health                                    # {"status":"UP"}
curl -s -m 2 localhost:8082/actuator/health || echo "listing-service is not reachable from the host"
```

- **Only the gateway serves the API on the host (8080).** Eureka's 8761 (dashboard) and Kafka's 9094 are published
  on purpose, for development; that is a decision to mention. No backend service and no database is reachable from
  the host: 8081–8085 and 5432 are refused.
- **Routes** (`api-gateway/src/main/resources/application.yaml`):

  | Path | Service | API |
  |---|---|---|
  | `/api/auth/**` | auth-service | REST `POST /api/auth/register`, `POST /api/auth/login` (public; hands out the JWT) |
  | `/api/auctions/**` | listing-service | GraphQL `POST /api/auctions/graphql` |
  | `/api/bids/**` | bidding-service | GraphQL `POST /api/bids/graphql` |
  | `/api/notifications/**`, `/ws/notifications/**` | notification-service | GraphQL `POST /api/notifications/graphql`, WebSocket |
  | `/api/payments/**` | payment-service | GraphQL `POST /api/payments/graphql`, Stripe webhook |

  The routes use `lb://<service-name>`: the gateway resolves each service through Eureka and load-balances
  across its instances. That covers the static-route requirement and is the "dynamic discovery" of the mandatory
  architecture. Every route except `/api/auth/**` (and the Stripe webhook) requires a valid JWT; the gateway
  turns it into the `X-User-Id` / `X-User-Role` headers.

### Postman, live

Run the folders **in this order** (Collection Runner, or request by request). Everything goes to
`{{baseUrl}}` = `http://localhost:8080`.

| Folder | Requests | Shows |
|---|---|---|
| Auth | 13 | register and login of the test users (JWT per role), duplicate → 409, ADMIN self-registration → 403, bad data → 400, wrong password → 401, admin login |
| Listings | 32 | create, read, list, cancel auctions; validation and permission errors; an auction that goes SCHEDULED → ACTIVE → ENDED by itself (about 35 s) |
| Bidding | 15 | two buyers bid; minimum-increment rule; only buyers may bid; the listing shows the new price; the auction ends SOLD to the highest bidder (about 40 s) |
| Notifications | 10 | OUTBID / AUCTION_WON / AUCTION_SOLD / PAYMENT_PENDING arrive for the right users; mark read; unread count |
| Payments | 12 | the winner's PENDING payment; who may see and pay it; declined card → FAILED → pay again → COMPLETED; paying twice → CONFLICT |
| Admin | 6 | the admin cancels an ACTIVE auction, which a seller may not |
| Flux complet | 20 | the whole story with brand-new users: register → auction → bids → OUTBID → SOLD → payment COMPLETED → notifications |

The whole collection takes about 2–3 minutes; the waiting requests pause until the scheduler should have acted.
Requests without a token, or with an invalid one, get `401` from the gateway itself.

## 4. Unit tests and coverage (criterion 4)

```bash
mvn test        # all modules, about 1-2 minutes → BUILD SUCCESS (keep Docker running, see below)
```

| Service | Tests run by `mvn test` | Service-layer line coverage (JaCoCo) |
|---|---|---|
| api-gateway | 5 | no service layer (whole module 88%) |
| auth-service | 9 | `AuthService` 100% |
| bidding-service | 7 | `BidService` 71%, `BiddingGrpcService` 100% (75% together) |
| listing-service | 41 | `AuctionService`, `AuctionLifecycleService`, `AuctionValidator` 100% |
| notification-service | 26 | `NotificationService` 100% |
| payment-service | 23 | `PaymentService` 89% |

**Show coverage:** open `<service>/target/site/jacoco/index.html` after `mvn test`. listing-service also enforces it:
`mvn -pl listing-service -am test` ends with `All coverage checks have been met` (the build fails below 60%).
Repositories are mocked with Mockito (`@Mock AuctionRepository` in `listing-service/.../AuctionServiceTest.java`),
which is why these tests need no PostgreSQL.

Most of these are plain unit tests with mocks. 17 of them start a real PostgreSQL/Kafka with Testcontainers, so
Docker must be running for `mvn test` too: `BidConcurrencyIntegrationTest` and `BidGraphQlApiTest` (bidding),
`KafkaListenerIntegrationTest` and `NotificationGraphQlApiTest` (notification), `PaymentFlowIntegrationTest` and
`StripeWebhookControllerTest` (payment).

listing-service keeps its integration tests (`*IT`) separate: they run only with `mvn verify`
(`mvn -pl listing-service -am verify`), which the CI workflow also runs.

## Points to mention, not to hide

- **Not quite "no REST".** auth-service (register/login) is REST, because it hands out the JWT that every GraphQL
  call needs. The Stripe webhook is REST because Stripe calls it. bidding-service still has its old REST endpoints
  (`POST /api/bids`, `GET /api/bids/{id}/highest`) next to GraphQL; Postman doesn't use them.
- **Published ports.** Eureka's 8761 and Kafka's 9094 are published for development (dashboard, local clients).
- **Non-root containers.** Only listing-service runs as a non-root user so far.
- **Cold-start `503`.** Right after a cold start, give the gateway a few seconds to see every service (section 1).
