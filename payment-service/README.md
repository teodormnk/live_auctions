# payment-service

Plata câștigătorului unei licitații. Port **8085**, bază de date `payment_db`.

## Ce face

1. Ascultă `auction.ended` (Kafka). Dacă licitația s-a încheiat `SOLD`, creează **o singură** plată `PENDING` pentru câștigător. `auction_id` este unic, așa că un eveniment livrat de două ori nu creează două plăți.
2. Publică `payment.pending`. notification-service îi anunță pe câștigător („ai de plătit”) și pe vânzător („se așteaptă plata”).
3. Câștigătorul plătește cu `payForAuction` (GraphQL). Rezultatul este `COMPLETED` sau `FAILED`. După `FAILED` se poate încerca din nou, iar după `COMPLETED` o nouă plată dă `CONFLICT`.
4. Publică `payment.completed` sau `payment.failed`, iar notification-service anunță participanții.

## Stripe (test mode) sau simulat

| `.env` | Furnizor |
|---|---|
| `STRIPE_SECRET_KEY` gol (implicit) | **SIMULATED**: totul merge fără cont Stripe |
| `STRIPE_SECRET_KEY=sk_test_...` | **STRIPE** în test mode: se creează un PaymentIntent, confirmat cu cardul de test `pm_card_visa` (sau `pm_card_chargeDeclined` cu `simulateDecline: true`) |
| `sk_live_...` | Refuzat la pornire, fără bani reali |

`PAYMENT_PROVIDER` (`auto` / `stripe` / `simulated`) forțează alegerea. Nu se stochează date de card: plata se face doar cu cardurile de test ale Stripe.

### Webhook (opțional)

`POST /api/payments/stripe/webhook`, singurul endpoint REST. Este public în Gateway, dar acceptă doar cereri semnate cu `STRIPE_WEBHOOK_SECRET`. Tratează `payment_intent.succeeded` și `payment_intent.payment_failed`. Local:

```bash
stripe listen --forward-to localhost:8080/api/payments/stripe/webhook
# copiază "whsec_..." afișat în .env la STRIPE_WEBHOOK_SECRET
```

Fără secret, endpoint-ul răspunde 404, iar plata se confirmă direct din răspunsul Stripe.

## API GraphQL

`POST /api/payments/graphql` prin Gateway, cu JWT. Schema este în `src/main/resources/graphql/payment.graphqls`.

```graphql
query { payment(auctionId: "12") { status amount currency provider failureReason } }
query { myPayments { auctionId status amount } }
mutation { payForAuction(auctionId: "12") { status providerRef } }
mutation { payForAuction(auctionId: "12", simulateDecline: true) { status failureReason } }
```

Erorile apar în `errors[].extensions.classification`:

| Clasificare | Când |
|---|---|
| `UNAUTHORIZED` | lipsește identitatea |
| `FORBIDDEN` | plătește altcineva decât câștigătorul |
| `NOT_FOUND` | licitația nu are plată sau apelantul nu e câștigătorul, vânzătorul ori un admin |
| `CONFLICT` | plata e deja făcută |
| `PROVIDER_UNAVAILABLE` | Stripe nu răspunde |

## Evenimente Kafka

| Topic | Direcție | Conținut |
|---|---|---|
| `auction.ended` | consumă | de la listing-service |
| `payment.pending` / `payment.completed` / `payment.failed` | publică | `{auctionId, paymentId, payerId, sellerId, amount, currency, status, provider, failureReason, timestamp}`, cheie `auctionId` |

## Rulare locală (fără Docker pentru serviciu)

```bash
docker compose -f payment-service/docker-compose.local.yml up -d   # Postgres pe 5436
docker compose up -d kafka                                          # Kafka pe localhost:9094
mvn -pl payment-service spring-boot:run
```

GraphiQL este la http://localhost:8085/api/payments/graphiql, cu antetele `X-User-Id` / `X-User-Role` adăugate manual. În Postman, cererile merg prin Gateway (`{{baseUrl}}/api/payments/graphql`) cu tokenul câștigătorului.

## Teste

```bash
mvn -pl payment-service -am verify
```

Testele unitare (Mockito) și cele de integrare (Testcontainers Postgres + Kafka) verifică fluxul `auction.ended` → plată → `payment.*`, regulile de acces, semnătura webhook-ului și refuzul cheilor live.
