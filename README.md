# Platformă de Licitații în Timp Real (stil eBay)

> **Document de arhitectură și listă de neclarități** — termen de predare: 23.10.2026  
> **Echipa:** `Hongu Ștefan`, `Lalu Vlăduț`, `Mincă Teodor`, `Nistor Laurențiu`

---

## Cuprins

1. [Prezentare generală](#1-prezentare-generală)
2. [Microservicii](#2-microservicii)
3. [Diagrama arhitecturală](#3-diagrama-arhitecturală)
4. [Fluxuri principale](#4-fluxuri-principale)
5. [Modelul de date](#5-modelul-de-date)
6. [Tehnologii alese](#6-tehnologii-alese)
7. [Containerizare (Docker Compose)](#7-containerizare-docker-compose)
8. [Testare cu Postman](#8-testare-cu-postman)
9. [Structura repository-ului](#9-structura-repository-ului)
10. [Împărțirea responsabilităților în echipă](#10-împărțirea-responsabilităților-în-echipă)
11. [Lista de neclarități](#11-lista-de-neclarități)

---

## 1. Prezentare generală

Proiectul este o platformă de licitații online în timp real. Un **vânzător** listează un articol cu un interval de timp și un preț de rezervă, **ofertanții** licitează cât timp licitația este activă, iar la expirare sistemul declară automat câștigătorul și inițiază plata.

Spre deosebire de un magazin clasic, prețul evoluează în timp, iar cele mai competitive oferte apar în ultimele secunde. De aceea contează două lucruri: **corectitudinea** (fiecare ofertă validă este înregistrată, iar câștigătorul este cel corect) și **viteza** (latență sub o secundă la acceptarea ofertei și la notificarea celorlalți participanți).

### Actori

| Actor | Rol în sistem |
|---|---|
| **Vânzător (Seller)** | Creează listări, setează timpul de start/încheiere, prețul de pornire și prețul de rezervă. |
| **Ofertant (Bidder)** | Plasează oferte și primește feedback (cea mai mare ofertă / depășit). |
| **Sistem (System)** | Validează ofertele, schimbă stările licitațiilor după timp, declară câștigătorul și declanșează plata și notificările. |
| **Administrator (Admin)** | Contul este creat automat la pornire din `.env` (nu se poate înregistra public). Poate anula orice licitație și poate vedea orice plată. |

### Funcționalități acoperite (MVP)

- Înregistrare, autentificare și roluri (`BUYER`, `SELLER`, `ADMIN`) cu JWT.
- Creare și căutare listări; ciclu de viață automat **SCHEDULED → ACTIVE → ENDED**.
- Plasare oferte cu validare (fereastră de timp, sumă minimă, vânzătorul nu poate licita la propriul articol), prin REST (`POST /api/bids`) sau GraphQL (`placeBid` la `POST /api/bids/graphql`).
- Notificări (depășit, câștigat, plată în așteptare): salvate și consultabile prin GraphQL (`POST /api/notifications/graphql`), plus transmitere în timp real prin WebSocket simplu, doar către destinatar (verificabil din Postman).
- Plată automată la închidere: `payment-service` creează plata câștigătorului; plata se face prin **Stripe (test mode)** dacă există o cheie de test în `.env`, altfel este simulată.
- Cont de administrator creat la pornire, care poate anula orice licitație și poate consulta orice plată.
- Log-uri pentru evenimentele majore (licitație pornită/încheiată, ofertă, plată) și health checks prin Actuator.

### În afara scopului (de discutat)

**Interfața grafică:** proiectul nu are frontend; interacțiunile se fac prin apeluri Postman către API Gateway, iar serviciile se rulează prin Docker Compose.

Livrarea fizică, sistemul de rating între utilizatori, recomandări și căutarea full-text avansată sunt în afara scopului inițial.

---

## 2. Microservicii

Aplicația este formată din **servicii de infrastructură** (Eureka, Gateway) și **servicii de business**. Fiecare serviciu de business are propria bază de date (*database per service*), fără tabele partajate.

| Serviciu | Port | Responsabilitate | Bază de date |
|---|---:|---|---|
| `discovery-server` | 8761 | **Eureka**: registru în care se înscriu serviciile; permite apeluri după nume logic, nu după IP. | — |
| `api-gateway` | 8080 | Punct de intrare pentru API. Rutează cererile (`lb://`), validează JWT și transmite identitatea către serviciile protejate. | — |
| `auth-service` | 8081 | Înregistrare, login și emitere JWT (`/api/auth/register`, `/api/auth/login`). Creează contul de admin la pornire. | `auth_db` |
| `listing-service` | 8082 | GraphQL pentru licitații și ciclul lor de viață (`SCHEDULED → ACTIVE → ENDED`); declară câștigătorul la închidere. | `listing_db` |
| `bidding-service` | 8083 | Primește și validează ofertele (REST `POST /api/bids` și GraphQL `POST /api/bids/graphql`); gestionează cea mai mare ofertă și ordinea corectă în condiții de concurență. | `bidding_db` |
| `notification-service` | 8084 | Consumă evenimente Kafka și salvează notificări. GraphQL: `POST /api/notifications/graphql`; WebSocket `/ws/notifications`; gRPC către listing pentru vânzătorul unei oferte. | `notification_db` |
| `payment-service` | 8085 | Creează plata câștigătorului la `auction.ended` (SOLD), o încasează prin Stripe (test mode) sau simulat, primește webhook-ul Stripe și publică evenimentele de plată. GraphQL: `POST /api/payments/graphql`. | `payment_db` |

Porturile din tabel sunt cele din interiorul rețelei Docker. Din afara ei sunt accesibile doar Gateway-ul (`8080`), Eureka (`8761`) și Kafka (`9094`); toate cererile API trec prin Gateway. Pe lângă portul HTTP, `listing-service` și `bidding-service` ascultă și pe porturile gRPC `9082`, respectiv `9083`, folosite doar între servicii.

### Comunicarea între servicii

- **Sincronă (REST/GraphQL/gRPC):** când răspunsul este necesar imediat. API-urile pentru clienți sunt REST sau GraphQL; între `bidding-service` și `listing-service`, starea licitației și oferta maximă se schimbă prin gRPC.
- **Asincronă (evenimente Kafka):** pentru evenimente care trebuie procesate fără ca serviciile să se blocheze reciproc.

| Eveniment | Topic Kafka | Producător | Consumator(i) configurați |
|---|---|---|---|
| `AuctionActivated` | `auction.activated` | `listing-service` | `notification-service` |
| `BidPlaced` | `bid.placed` | `bidding-service` | `notification-service` (anunță vânzătorul) |
| `BidderOutbid` | `bidder.outbid` | `bidding-service` | `notification-service` |
| `AuctionEnded` | `auction.ended` | `listing-service` | `notification-service`, `bidding-service`, `payment-service` |
| `PaymentPending` / `PaymentCompleted` / `PaymentFailed` | `payment.pending`, `payment.completed`, `payment.failed` | `payment-service` | `notification-service` |

Kafka folosește un broker KRaft pentru dezvoltare. Serviciile din Docker Compose se conectează la `kafka:9092`; clienții rulați pe host se conectează la `localhost:9094`.

---

## 3. Diagrama arhitecturală

```mermaid
flowchart TB
    subgraph CLIENT["Client"]
        FE["Postman<br/>(client de test: REST, GraphQL și WebSocket)"]
    end

    subgraph EDGE["Punct de intrare"]
        GW["API Gateway<br/>Spring Cloud Gateway :8080<br/>JWT · routing lb://"]
    end

    EUR[("Eureka Server<br/>Service Discovery :8761")]
    KAFKA{{"Apache Kafka<br/>KRaft · evenimente"}}

    subgraph SERVICES["Microservicii de business"]
        AUTH["auth-service<br/>:8081"]
        LIST["listing-service<br/>:8082"]
        BID["bidding-service<br/>:8083"]
        NOTIF["notification-service<br/>:8084"]
        PAY["payment-service<br/>:8085"]
    end

    subgraph DATA["Baze de date (PostgreSQL)"]
        DB1[("auth_db")]
        DB2[("listing_db")]
        DB3[("bidding_db")]
        DB4[("notification_db")]
        DB5[("payment_db")]
    end

    STRIPE["Stripe<br/>(test mode)"]

    FE -- "REST / GraphQL + JWT" --> GW
    FE <-- "WebSocket opțional" --> GW

    GW -- "route" --> AUTH
    GW -- "route" --> LIST
    GW -- "route" --> BID
    GW -- "route" --> NOTIF
    GW -- "route" --> PAY

    GW -. "descoperă instanțe" .-> EUR
    AUTH -. "register / heartbeat" .-> EUR
    LIST -. "register / heartbeat" .-> EUR
    BID -. "register / heartbeat" .-> EUR
    NOTIF -. "register / heartbeat" .-> EUR
    PAY -. "register / heartbeat" .-> EUR

    BID -- "gRPC GetAuction" --> LIST
    LIST -- "gRPC GetHighestBid" --> BID

    LIST -- "auction.activated, auction.ended" --> KAFKA
    BID -- "bid.placed, bidder.outbid" --> KAFKA
    KAFKA -- "auction.ended, bidder.outbid" --> NOTIF
    KAFKA -- "auction.ended" --> BID
    KAFKA -- "auction.ended" --> PAY
    PAY -- "payment.pending / completed / failed" --> KAFKA
    KAFKA -- "payment.*" --> NOTIF

    AUTH --- DB1
    LIST --- DB2
    BID --- DB3
    NOTIF --- DB4
    PAY --- DB5
    PAY <-- "API + webhook" --> STRIPE
```

**Cum se citește:** clientul trimite cererile API prin Gateway. Gateway-ul folosește Eureka pentru a găsi serviciul țintă, validează JWT-urile pe rutele protejate și transmite identitatea utilizatorului în antete interne. Fiecare serviciu scrie doar în propria bază de date. Evenimentele asincrone circulă prin Kafka. Notificările sunt accesibile prin Gateway la `POST /api/notifications/graphql` și `ws://.../ws/notifications`; ambele rute necesită JWT.

---

## 4. Fluxuri principale

### 4.1 Plasarea unei oferte

```mermaid
sequenceDiagram
    autonumber
    actor B as Ofertant (Postman)
    participant GW as API Gateway
    participant BID as bidding-service
    participant LIST as listing-service
    participant DB as bidding_db
    participant K as Kafka
    participant N as notification-service

    B->>GW: POST /api/bids {auctionId, amount} sau placeBid (GraphQL) + JWT
    GW->>GW: validează JWT și transmite identitatea
    GW->>BID: forward (descoperit prin Eureka)
    BID->>LIST: gRPC GetAuction (starea licitației și prețul minim)
    LIST-->>BID: ACTIVE, endTime, currentPrice
    BID->>DB: tranzacție: blochează starea licitației și inserează oferta
    DB-->>BID: OK
    BID-->>B: 201 {status: HIGHEST}
    BID->>K: bid.placed
    BID->>K: bidder.outbid (dacă exista o ofertă anterioară)
    K->>N: bidder.outbid
    N->>DB: salvează notificarea
    B->>GW: POST /api/notifications/graphql (myNotifications) + JWT
    GW->>N: forward cu X-User-Id derivat din JWT
    N-->>B: notificările utilizatorului
```

Oferta este acceptată doar dacă licitația este `ACTIVE`, ora serverului este mai mică decât `endTime`, suma respectă pasul minim, iar ofertantul nu este vânzătorul. **Ora serverului este cea autoritară**, nu ora clientului.

### 4.2 Închiderea licitației și plata

```mermaid
sequenceDiagram
    autonumber
    participant S as Scheduler (listing-service)
    participant LIST as listing-service
    participant BID as bidding-service
    participant K as Kafka
    participant PAY as payment-service
    participant ST as Stripe
    participant N as notification-service

    S->>LIST: endTime atins -> ACTIVE → ENDED
    LIST->>BID: gRPC GetHighestBid
    BID-->>LIST: cea mai mare ofertă validă
    LIST->>LIST: compară oferta cu prețul de rezervă
    LIST->>K: auction.ended {winnerId, finalPrice}
    K->>BID: auction.ended (blochează alte oferte)
    K->>N: auction.ended (notificări)
    K->>PAY: auction.ended (SOLD)
    PAY->>PAY: plată PENDING (una per licitație)
    PAY->>ST: creează PaymentIntent (doar cu cheie Stripe)
    PAY->>K: payment.pending
    K->>N: „ai de plătit” / „se așteaptă plata”
    actor W as Câștigător (Postman)
    W->>PAY: payForAuction (GraphQL, prin Gateway)
    PAY->>ST: confirmă PaymentIntent cu card de test
    ST-->>PAY: succeeded / declined (+ webhook opțional)
    PAY->>K: payment.completed sau payment.failed
    K->>N: „plată confirmată” / „expediază coletul”
```

### 4.3 Ciclul de viață al unei licitații

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED: vânzătorul creează licitația
    SCHEDULED --> ACTIVE: startTime atins
    SCHEDULED --> CANCELLED: anulare
    ACTIVE --> ENDED: endTime atins
    ACTIVE --> CANCELLED: anulare admin
    ENDED --> [*]
    CANCELLED --> [*]
```

---

## 5. Modelul de date

Tabelele de mai jos sunt cele create de migrările Flyway ale fiecărui serviciu (`src/main/resources/db/migration`).

**auth_db**
- `users(id, username UNIQUE, email UNIQUE, password, role, enabled, created_at)` — parola este stocată ca hash BCrypt; `role` este `BUYER`, `SELLER` sau `ADMIN`

**listing_db**
- `auctions(id, seller_id, title, description, start_price, reserve_price, min_increment, start_time, end_time, status, outcome, current_price, winner_id, version, created_at)` — `outcome` este `SOLD` sau `NO_WINNER` după închidere

**bidding_db**
- `bids(id, auction_id, bidder_id, amount, placed_at, status)` — index pe `(auction_id, amount DESC, placed_at ASC)`
- `auction_state(auction_id, highest_bid_id, highest_amount, version, ended)` — rândul este blocat (`PESSIMISTIC_WRITE`) la fiecare ofertă, iar `ended` devine `true` la `auction.ended`

**notification_db**
- `notifications(id, user_id, type, auction_id, message, is_read, created_at, dedup_key)` — `dedup_key` unic, ca un eveniment Kafka livrat de două ori să nu creeze două notificări

**payment_db**
- `payments(id, auction_id UNIQUE, payer_id, seller_id, amount, currency, status, provider, provider_ref, failure_reason, created_at, updated_at, version)` — `auction_id` unic, ca un `auction.ended` livrat de două ori să nu creeze două plăți

> Referințele între servicii (`seller_id`, `auction_id`) sunt identificatori simpli, fără foreign key între baze de date diferite.

---

## 6. Tehnologii alese

| Componentă | Tehnologie | Motivație |
|---|---|---|
| Limbaj backend | **Java 21** | Compatibil cu ecosistemul Spring Cloud. |
| Framework microservicii | **Spring Boot 3.x** (Web, Data JPA, Validation, Security, Actuator) | Integrare cu Eureka și infrastructura Spring. |
| Service Discovery | **Spring Cloud Netflix Eureka** | Registru și descoperirea serviciilor. |
| API Gateway | **Spring Cloud Gateway** | Rutare și validarea JWT la intrarea în API. |
| Comunicare sincronă | **REST/GraphQL pentru API-uri publice; gRPC pentru bidding ↔ listing** | Apeluri interne folosesc contractele protobuf din `contracts`; REST-ul rămâne disponibil pentru compatibilitate. |
| Comunicare asincronă | **Apache Kafka** (Spring Kafka, KRaft) | Evenimente persistente între servicii; brokerul de dezvoltare rulează în Docker Compose. |
| Timp real către client | **WebSocket simplu** în `notification-service`, plus GraphQL pentru istoricul notificărilor | GraphQL poate fi verificat din Postman (și în Collection Runner); WebSocket-ul manual, din Postman. |
| Securitate | **Spring Security + JWT** | JWT emis de `auth-service`, validat de Gateway pe rutele protejate. |
| Baze de date | **PostgreSQL 16** | Bază de date separată pentru fiecare serviciu. |
| Migrări schemă | **Flyway** în fiecare serviciu cu bază de date | Versionarea schemei bazelor de date. |
| Plăți | **Stripe** (test mode, `stripe-java`) sau plată simulată | Fără bani reali; cheile `sk_live_` sunt refuzate. Fără cheie în `.env`, plățile sunt simulate, ca proiectul să ruleze fără cont Stripe. |
| Containerizare | **Docker + Docker Compose**, build multi-stage per serviciu | Pornirea infrastructurii și serviciilor local. |
| Testare API | **Postman** | Testarea endpoint-urilor și a fluxurilor. |
| Testare cod | **JUnit 5, Mockito, Testcontainers, JaCoCo** | Teste unitare și de integrare (cu PostgreSQL și Kafka reale în Docker); JaCoCo măsoară acoperirea codului. |
| CI | **GitHub Actions** (`.github/workflows/ci.yml`) | La fiecare push și pull request rulează `mvn verify` și build-ul imaginilor Docker. |
| Observabilitate | **Spring Actuator și log-uri** | Health checks și diagnosticare. |
| Build | **Maven** (multi-module) | Build pentru modulele proiectului. |
| Control versiuni | **Git + GitHub** | Lucru colaborativ și integrarea modificărilor. |

---

## 7. Containerizare (Docker Compose)

### Pornire

Cerințe: Docker Desktop pornit. Pentru build și teste fără Docker Compose: Java 21 și Maven.

1. Copiază `.env.example` în `.env`, în rădăcina repository-ului. Fără `.env`, `docker compose` se oprește cu mesajul `Set ADMIN_USERNAME in .env`.

   ```bash
   cp .env.example .env
   ```

2. Pornește tot stack-ul:

   ```bash
   docker compose up -d --build
   docker compose ps
   ```

3. Așteaptă ca toate containerele să fie `healthy`. În primele aproximativ 30 de secunde după pornirea Gateway-ului, cererile pot primi `503 Service Unavailable`: Gateway-ul încă nu a aflat de la Eureka unde rulează serviciile. Cererea se repetă după câteva secunde.

4. Oprire: `docker compose down` (păstrează datele) sau `docker compose down -v` (șterge și bazele de date).

Variabilele din `.env`:

| Variabilă | Rol |
|---|---|
| `JWT_SECRET` | Cheia cu care `auth-service` semnează tokenurile și Gateway-ul le verifică; minimum 32 de caractere. |
| `ADMIN_USERNAME`, `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Contul de administrator creat la pornirea `auth-service`. Se autentifică normal, la `POST /api/auth/login`. |
| `STRIPE_SECRET_KEY` | Gol = plăți simulate. O cheie de test Stripe (`sk_test_...`) = plăți prin Stripe test mode. Cheile `sk_live_` sunt refuzate. |
| `STRIPE_WEBHOOK_SECRET` | Opțional, pentru webhook-ul Stripe (`stripe listen --forward-to localhost:8080/api/payments/stripe/webhook`). |

### Build și teste

```bash
export JWT_SECRET=ci-jwt-secret-minimum-length-32-characters-long   # aceeași valoare ca în CI
mvn test      # testele rulate de Surefire (clasele *Test)
mvn verify    # în plus testele *IT din listing-service (Failsafe); aceasta este comanda din CI
```

Multe teste pornesc PostgreSQL și Kafka reale în Docker prin Testcontainers (de exemplu `PaymentFlowIntegrationTest`, `KafkaListenerIntegrationTest`, `BidConcurrencyIntegrationTest`), deci Docker trebuie să fie pornit și pentru `mvn test`.

Raportul de acoperire JaCoCo se generează la fiecare rulare, în `<modul>/target/site/jacoco/index.html` (de exemplu `payment-service/target/site/jacoco/index.html`).

### Kafka

Pentru a verifica brokerul Kafka:

```bash
docker compose logs kafka
```

Kafka folosește două adrese, în funcție de locul din care se conectează clientul:

| Client | Bootstrap server |
|---|---|
| Serviciu pornit în Docker Compose | `kafka:9092` |
| Aplicație pornită local, în IDE sau din terminal | `localhost:9094` |

Brokerul folosește listener-ele `INTERNAL` și `EXTERNAL`, plus listener-ul `CONTROLLER` necesar modului KRaft. În configurația locală este un singur broker, potrivit pentru dezvoltare, nu pentru disponibilitate ridicată.

### Porturi și configurație

Porturile publicate pe host sunt doar Gateway `8080`, Eureka `8761` (dashboard la `http://localhost:8761`) și Kafka `9094`. Serviciile de business, inclusiv `auth-service`, și bazele de date nu sunt publicate; toate cererile trec prin Gateway (de exemplu `POST http://localhost:8080/api/auth/login`). Pentru notificări, endpoint-ul este `POST http://localhost:8080/api/notifications/graphql`, iar pentru plăți `POST http://localhost:8080/api/payments/graphql`; ambele necesită JWT.

Configurația sensibilă (parola de admin, chei Stripe și secretul JWT) se păstrează în `.env`, care este în `.gitignore`. Repository-ul conține doar valori demonstrative, în `.env.example`; în CI, datele de admin vin din GitHub Secrets. În rețeaua Compose, serviciile se conectează folosind numele serviciului, de exemplu `kafka:9092` sau `discovery-server:8761/eureka`.

---

## 8. Testare cu Postman

În repository, în `postman/`:

- `Auction-Platform.postman_collection.json` — colecția API (108 cereri, toate prin Gateway), organizată pe funcționalități.
- `local.postman_environment.json` — environment-ul **Local**, cu `baseUrl=http://localhost:8080`, datele contului de admin (aceleași ca în `.env.example`) și variabilele completate de teste.
- Cererile pentru rutele protejate folosesc **Bearer Token**. Nu trimite manual `X-User-Id` prin Gateway; Gateway-ul derivă identitatea și rolul din JWT.
- Cererile merg prin Gateway. Pentru notificări folosește `POST http://localhost:8080/api/notifications/graphql` (query `myNotifications`); tokenul determină utilizatorul ale cărui notificări sunt returnate.
- WebSocket-ul notificărilor poate fi testat separat din Postman la `ws://localhost:8080/ws/notifications`, cu antetul `Authorization: Bearer <token>`; fiecare utilizator primește doar notificările lui. Detalii: `notification-service/README.md`.

### Rularea colecției

Importă cele două fișiere în Postman, selectează environment-ul **Local**, apoi **Run collection** pe toată colecția, în ordinea folderelor. Stack-ul trebuie să fie pornit (secțiunea 7). Rularea durează aproximativ 2-3 minute, pentru că unele cereri așteaptă pornirea și închiderea automată a licitațiilor.

| Folder | Ce verifică |
|---|---|
| Auth | Înregistrarea și login-ul utilizatorilor de test, login-ul de admin și erorile: utilizator duplicat (409), ADMIN la înregistrare (403), date invalide (400), parolă greșită (401). |
| Listings | Creare, citire, listare și anulare licitații, erori de validare și de permisiuni, o licitație care trece singură prin `SCHEDULED → ACTIVE → ENDED`. |
| Bidding | Oferte de la doi cumpărători, regula pasului minim, doar cumpărătorii pot licita, prețul actualizat în listing, închiderea `SOLD` către cel mai mare ofertant. |
| Notifications | Notificările `OUTBID`, `AUCTION_WON`, `AUCTION_SOLD` și `PAYMENT_PENDING` ajung la utilizatorii corecți; marcare ca citit și numărul de necitite. |
| Payments | Plata `PENDING` a câștigătorului, cine o poate vedea și plăti, card refuzat (`FAILED`), apoi `COMPLETED`, iar a doua plată dă `CONFLICT`. |
| Admin | Adminul anulează o licitație `ACTIVE`, lucru pe care vânzătorul nu îl poate face. |
| Flux complet | Tot scenariul cu utilizatori noi: înregistrare, licitație, oferte, `OUTBID`, `SOLD`, plată `COMPLETED`, notificări. |

Ghidul pentru prezentare, cu comenzile și ce se arată la fiecare criteriu, este în `docs/demo-week10.md`.

### Fluxul manual principal

1. Înregistrează un vânzător la `POST /api/auth/register` și autentifică-l la `POST /api/auth/login`.
2. Cu tokenul vânzătorului, creează o licitație prin GraphQL la `POST /api/auctions/graphql`.
3. Înregistrează doi utilizatori `BUYER` și autentifică-i separat; fiecare cont primește propriul token.
4. Așteaptă ca licitația să devină `ACTIVE`.
5. Primul cumpărător plasează o ofertă la `POST /api/bids` (REST).
6. Al doilea cumpărător plasează o ofertă mai mare, de exemplu prin GraphQL: `mutation { placeBid(input: {auctionId: "1", amount: 30}) { id amount status } }` la `POST /api/bids/graphql`.
7. Cu tokenul primului cumpărător, verifică `myNotifications` la `POST /api/notifications/graphql`; răspunsul trebuie să conțină o notificare `OUTBID`.
8. După `endTime`, licitația devine `ENDED` cu `outcome: SOLD`, iar câștigătorul are o plată `PENDING` (query `payment(auctionId: "1")` la `POST /api/payments/graphql`).
9. Cu tokenul câștigătorului, plătește cu `payForAuction`; plata devine `COMPLETED`, iar vânzătorul primește notificarea `PAYMENT_COMPLETED`. Cu `simulateDecline: true` se simulează un card refuzat (`FAILED`), după care plata se poate reîncerca.
10. Verifică și cazurile negative: fără token la o rută protejată (`401` de la Gateway), rol greșit (`403` la REST, eroare `FORBIDDEN` la GraphQL) și ofertă după închiderea licitației (`409`).

Pentru operațiile de administrator, autentifică-te la `POST /api/auth/login` cu `ADMIN_USERNAME` și `ADMIN_PASSWORD` din `.env`.

---

## 9. Structura repository-ului

```text
live_auctions/
├── README.md
├── pom.xml                      # proiect Maven multi-module (+ JaCoCo)
├── docker-compose.yml           # tot stack-ul
├── docker-compose.discovery.yml # doar Eureka, pentru rulare locală din IDE
├── .env.example                 # model pentru .env
├── .github/workflows/ci.yml     # GitHub Actions: mvn verify + docker compose build
├── contracts/                   # fișierele .proto (gRPC) comune
├── discovery-server/
├── api-gateway/
├── auth-service/
├── listing-service/
├── bidding-service/
├── notification-service/
├── payment-service/
├── docs/
│   └── demo-week10.md           # ghidul pentru prezentare (criteriile evaluării)
└── postman/
    ├── Auction-Platform.postman_collection.json
    └── local.postman_environment.json
```

Fiecare serviciu are propriul `Dockerfile`. `contracts`, `listing-service`, `bidding-service`, `notification-service` și `payment-service` au și un `README.md` cu detalii despre API și configurație.

---

## 10. Împărțirea responsabilităților în echipă

| Membru | Responsabilitate principală |
|---|---|
| `Mincă Teodor` | Infrastructură: Eureka, Gateway, Docker Compose, CI, auth-service |
| `Hongu Ștefan` | listing-service (ciclul de viață, scheduler) + Postman |
| `Nistor Laurențiu` | bidding-service (validare, concurență, gRPC și GraphQL) + teste de concurență |
| `Lalu Vlăduț` | notification-service, payment-service, documentație |

---

## 11. Lista de neclarități

Întrebări și provocări anticipate pentru discuția de la laborator. Cele marcate cu ⭐ pot influența cel mai mult arhitectura. Ce am ales în implementare pentru o parte dintre ele este rezumat în [11.1](#111-ce-am-ales-în-implementare).

### A. Cerințe și limitele proiectului

1. ⭐ **Livrarea evenimentelor Kafka:** ce garanții de livrare sunt necesare pentru proiect și este necesar un *outbox pattern* pentru publicarea evenimentelor?
2. ⭐ **Câte microservicii sunt așteptate** pentru o echipă de 4 studenți? Cele 5 servicii de business sunt prea multe sau prea puține?
3. ⭐ **Notificările în timp real fără interfață:** este suficient să le demonstrăm prin REST și printr-o conexiune WebSocket deschisă din Postman?
4. **Integrarea cu Stripe:** este necesar test mode sau este acceptabil și un serviciu de plată simulat?
5. **Ce înseamnă „pregătit pentru deploy local”**: este suficient `docker compose up`, sau sunt necesare și build automat ori imagini publicate?

### B. Docker și Kafka

6. **Ordinea de pornire:** `depends_on` cu `service_healthy` este suficient pentru Eureka → servicii → Gateway, sau trebuie tratată și întârzierea până când serviciile se înregistrează?
7. **Rețeaua:** cum configurăm `localhost` versus numele containerului pentru Eureka, baze de date și Kafka când serviciile rulează atât local, cât și în Compose? Sunt suficiente profile Spring separate (`local` / `docker`)?
8. **PostgreSQL:** este preferabilă o singură instanță cu mai multe baze sau câte un container per serviciu?
9. **Timpul de pornire:** este rezonabilă pornirea tuturor containerelor Java pe un laptop obișnuit? Sunt necesare limite de memorie?
10. **Persistența datelor:** păstrăm volumele la `docker compose down` sau recreăm schema la fiecare rulare?

### C. Eureka

11. **Întârzierea de înregistrare/descoperire:** reducem intervalele de heartbeat și cache în dezvoltare? Care sunt compromisurile?
12. **Self-preservation mode:** dezactivăm avertismentele Eureka în dezvoltare?
13. **Disponibilitate Eureka:** sunt necesare mai multe instanțe Eureka sau este suficient să documentăm limitarea unei singure instanțe?
14. **Demonstrarea scalării:** este suficient să arătăm două instanțe ale unui serviciu înregistrate în Eureka și load balancing prin Gateway?

### D. API Gateway

15. ⭐ **Unde se validează JWT-ul:** doar la Gateway sau și în fiecare serviciu? Cum protejăm serviciile de apeluri directe care ocolesc Gateway-ul?
16. ⭐ **WebSocket prin Gateway:** cum autentificăm conexiunea din Postman — cu token în antetul handshake-ului sau în query string? Este suficient WebSocket simplu, fără STOMP?
17. **Rate limiting:** introducem Redis pentru limitare sau este suficientă o soluție mai simplă, în memorie?
18. **CORS:** fără frontend, este necesar să configurăm CORS în Gateway?
19. **Agregarea răspunsurilor:** clientul face cereri separate pentru date din servicii diferite sau expunem un endpoint care le combină?

### E. Comunicarea între servicii și consistență

20. ⭐ **Ordinea ofertelor:** blocăm rândul licitației în PostgreSQL (`SELECT ... FOR UPDATE`) sau folosim blocare optimistă cu `version`? Cum demonstrăm corectitudinea printr-un test de concurență?
21. ⭐ **Sursa de adevăr pentru timp:** cum evităm acceptarea unei oferte după `endTime`, înainte ca scheduler-ul să schimbe starea în `ENDED`?
22. **Dacă `listing-service` este indisponibil** când `bidding-service` îl apelează, respingem oferta sau folosim o copie locală actualizată prin evenimente?
23. **Consistența între baza de date și Kafka:** dacă salvarea ofertei reușește, dar publicarea în Kafka eșuează, folosim *outbox pattern* sau documentăm riscul?
24. **Idempotență:** dacă `AuctionEnded` este livrat de mai multe ori către un consumator, cum prevenim procesarea duplicată?
25. **Fluxul de plată eșuat:** dacă plata nu se finalizează într-un termen, trecem la al doilea ofertant sau anulăm vânzarea?
26. **Închiderea cu mai multe instanțe de `listing-service`:** folosim blocare în baza de date (de exemplu ShedLock) pentru a preveni procesarea duplicată de către schedulere?
27. **Anti-sniping:** prelungim licitația dacă sosește o ofertă în ultimele secunde sau lăsăm funcționalitatea în afara scopului?

### F. Securitate și date

28. **Stocarea parolelor și a secretelor:** sunt BCrypt și variabilele de mediu pentru cheile Stripe și secretul JWT suficiente pentru nivelul proiectului?
29. **Datele financiare:** este corect să nu stocăm datele cardului și să le lăsăm exclusiv la Stripe?
30. **Rolul Admin:** cum este creat primul administrator și ce operațiuni minime trebuie să poată face?

### G. Testare și observabilitate

31. **Postman și fluxuri temporizate:** este acceptabil să folosim licitații scurte în mediul de test pentru a verifica închiderea automată?
32. **Testarea WebSocket:** este suficientă verificarea REST în Collection Runner/Newman și verificarea manuală a WebSocket-ului?
33. **Observabilitate:** sunt suficiente log-urile și Actuator sau sunt necesare Prometheus, Grafana ori tracing distribuit?

### 11.1 Ce am ales în implementare

| Întrebare | Ce am ales |
|---|---|
| 1, 23 (livrare Kafka, outbox) | Fără *outbox pattern*. Evenimentele se publică după salvarea în baza de date; dacă Kafka nu este disponibil, evenimentul se pierde, dar este scris complet în log. Consumatorii sunt idempotenți (vezi 24). |
| 3, 16, 32 (notificări fără interfață, WebSocket) | Notificările se salvează și se citesc prin GraphQL (`myNotifications`) și se transmit în timp real prin WebSocket simplu, fără STOMP. Conexiunea se autentifică cu token în antetul `Authorization` la handshake. |
| 4, 29 (Stripe) | Stripe în test mode, dacă `.env` conține o cheie `sk_test_`; altfel plată simulată. Datele cardului nu ajung în sistem. |
| 5 (deploy local) | `docker compose up --build`, plus GitHub Actions care rulează testele și build-ul imaginilor la fiecare push. |
| 6, 11 (ordinea de pornire) | `depends_on` cu `service_healthy`. Gateway-ul poate răspunde `503` în primele aproximativ 30 de secunde, până preia lista de servicii de la Eureka (vezi secțiunea 7). |
| 8 (PostgreSQL) | Câte un container PostgreSQL pentru fiecare serviciu. |
| 15 (unde se validează JWT) | La Gateway, care transmite identitatea în antetele `X-User-Id` și `X-User-Role`. Serviciile nu sunt publicate pe host, deci nu pot fi apelate ocolind Gateway-ul. |
| 20 (ordinea ofertelor) | Blocare pesimistă pe rândul `auction_state` (`PESSIMISTIC_WRITE`), verificată de un test de concurență (`BidConcurrencyIntegrationTest`). |
| 21 (ora autoritară) | `bidding-service` compară ora serverului cu `endTime` primit prin gRPC și respinge oferta, chiar dacă scheduler-ul nu a închis încă licitația. |
| 24 (idempotență) | `notification-service` are `dedup_key` unic, `payment-service` are `auction_id` unic, iar evenimentele duplicate sunt ignorate. |
| 25 (plată eșuată) | Câștigătorul poate reîncerca plata; nu se trece automat la al doilea ofertant. |
| 30 (rolul Admin) | Primul admin este creat la pornire din `.env`; nu se poate înregistra public. Poate anula orice licitație și vedea orice plată. |

---