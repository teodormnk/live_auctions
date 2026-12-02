# notification-service

Citește evenimentele licitațiilor din **Kafka**, le salvează ca notificări în `notification_db` și le trimite
în timp real pe **WebSocket**. Utilizatorii își citesc notificările prin **GraphQL**. Nu există API REST.

| | |
|---|---|
| Port HTTP | `8084` (GraphQL, WebSocket, `/actuator/health`) |
| Bază de date | `notification_db` (PostgreSQL, schema din Flyway: `db/migration`) |
| Apelează | `listing-service` prin **gRPC** (`ListingService.GetAuction`, `contracts/listing.proto`) |
| Prin Gateway | `/api/notifications/**` și `/ws/notifications/**` (ambele cer JWT) |

## Evenimente consumate (Kafka, consumer group `notification-service`)

Mesajele sunt JSON simplu (fără headere de tip Java), iar cheia e `auctionId`, deci evenimentele aceleiași licitații vin în ordine.

| Topic | Producător | Cine primește notificarea | Tip |
|---|---|---|---|
| `auction.activated` | listing-service | vânzătorul | `AUCTION_STARTED` |
| `auction.ended` (`SOLD`) | listing-service | câștigătorul + vânzătorul | `AUCTION_WON`, `AUCTION_SOLD` |
| `auction.ended` (`NO_WINNER`) | listing-service | vânzătorul | `AUCTION_NO_WINNER` |
| `bidder.outbid` | bidding-service | ofertantul depășit | `OUTBID` |
| `bid.placed` | bidding-service | vânzătorul (aflat prin gRPC de la listing) | `NEW_BID` |

Formatul JSON așteptat e definit de record-urile din `src/main/java/.../events/`, cu aceleași câmpuri ca în listing și bidding.

- **Idempotență:** Kafka livrează „cel puțin o dată”. Fiecare notificare are un `dedup_key` unic (ex. `OUTBID:14:5:6:150.00`), așa că un mesaj livrat de două ori nu creează două notificări.
- **Erori:** un mesaj care eșuează e reîncercat de 3 ori, la 1 s distanță. Apoi e scris în log și sărit, ca să nu blocheze partiția. Un JSON invalid e sărit imediat.
- **gRPC indisponibil:** dacă listing-service nu răspunde în 3 s, notificarea `NEW_BID` pentru vânzător se pierde (apare în log). Consumul continuă.

## GraphQL: `POST /api/notifications/graphql`

Schema este în `src/main/resources/graphql/notification.graphqls`. Utilizatorul e identificat din headerele `X-User-Id` / `X-User-Role`, pe care Gateway-ul le pune din JWT.

```graphql
query { myNotifications(unreadOnly: false, limit: 50) { id type auctionId message read createdAt } }
query { unreadCount }
mutation { markNotificationRead(id: "<uuid>") { id read } }
mutation { markAllNotificationsRead }
```

Erorile au codul în `errors[].extensions.classification`:
- `UNAUTHORIZED`: lipsesc headerele de identitate;
- `NOT_FOUND`: id-ul nu există sau aparține altui utilizator.

## WebSocket: `ws://localhost:8080/ws/notifications`

WebSocket simplu, fără STOMP. În Postman: **New → WebSocket**, header `Authorization: Bearer <token>`, apoi **Connect**.
Fiecare notificare nouă a utilizatorului sosește ca JSON, cu aceleași câmpuri ca tipul GraphQL `Notification`. Mesajele ajung doar la destinatar.
Conexiunile sunt ținute în memorie: cu mai multe instanțe, push-ul vine doar de la instanța la care ești conectat. `myNotifications` are oricum lista completă.

## Rulare locală (profil `local`)

```bash
docker compose -f notification-service/docker-compose.local.yml --profile kafka up -d   # Postgres :5435 + Kafka :9092
mvn -pl notification-service -am spring-boot:run
```

- GraphiQL: http://localhost:8084/api/notifications/graphiql. Adaugă tu headerele `X-User-Id` și `X-User-Role`.
- Un eveniment de test, trimis de mână:

```bash
docker compose -f notification-service/docker-compose.local.yml exec kafka \
  /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 --topic auction.ended
{"auctionId":1,"sellerId":7,"title":"Ceas","outcome":"SOLD","winnerId":42,"finalPrice":180.00}
```

## Teste

`mvn -pl notification-service -am verify` (cere Docker pentru Testcontainers: Postgres + Kafka).
