# Platformă de Licitații în Timp Real (stil eBay)

> **Document de arhitectură și listă de neclarități** — termen de predare: 23.10.2026
> **Echipa:** `<Nume 1>`, `<Nume 2>`, `<Nume 3>`, `<Nume 4>`
> **Curs / Laborator:** `<completați>` · **Cadru didactic:** andreea.iacob@unitbv.ro (colaborator în repository)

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
| **Ofertant (Bidder)** | Plasează oferte și primește instantaneu feedback (cea mai mare ofertă / depășit). |
| **Sistem (System)** | Validează ofertele, schimbă stările licitațiilor după timp, declară câștigătorul, declanșează plata și notificările. |
| **Administrator (Admin)** | Monitorizează platforma, investighează fraude și dispute, poate suspenda utilizatori sau anula listări. |

### Funcționalități acoperite (MVP)

- Înregistrare, autentificare, roluri (`BUYER`, `SELLER`, `ADMIN`) cu JWT.
- Creare și căutare listări; ciclu de viață automat **SCHEDULED → ACTIVE → ENDED**.
- Plasare oferte cu validare (fereastră de timp, sumă minimă, vânzătorul nu poate licita la propriul articol).
- Notificări (depășit, câștigat, plată în așteptare): salvate și consultabile prin REST, plus transmitere în timp real prin WebSocket simplu (opțional, verificabil din Postman).
- Plată automată la închidere prin **Stripe (test mode)**.
- Endpoint-uri de administrare și log-uri structurate ale evenimentelor majore.

### În afara scopului (de discutat)

**Interfața grafică:** proiectul nu are frontend; toate interacțiunile se fac prin apeluri Postman către API Gateway, iar rularea se face prin Docker Compose.
Livrarea fizică, sistemul de rating între utilizatori, recomandări, căutare full-text avansată.

---

## 2. Microservicii

Aplicația este formată din **servicii de infrastructură** (Eureka, Gateway) și **servicii de business**. Fiecare serviciu de business are propria bază de date (*database per service*), nu există tabele partajate între servicii.

| Serviciu | Port | Responsabilitate | Bază de date |
|---|---|---|---|
| `discovery-server` | 8761 | **Eureka**: registru în care se înscriu toate serviciile; permite apeluri după nume logic, nu după IP. | — |
| `api-gateway` | 8080 | Punct unic de intrare. Rutează cererile către servicii (`lb://`), validează JWT, aplică CORS și rate limiting. | — |
| `auth-service` | 8081 | Înregistrare, login, emitere JWT, gestionare roluri, suspendare conturi (admin). | `auth_db` |
| `listing-service` | 8082 | CRUD listări, căutare, **ciclul de viață al licitației** (scheduler care trece SCHEDULED→ACTIVE→ENDED), declară câștigătorul la închidere. | `listing_db` |
| `bidding-service` | 8083 | Primește și **validează ofertele**, le salvează, ține cea mai mare ofertă curentă, garantează ordinea corectă sub concurență. | `bidding_db` |
| `notification-service` | 8084 | Consumă evenimente, le salvează ca notificări (`GET /api/notifications`) și le trimite în timp real printr-un endpoint WebSocket simplu (opțional); păstrează istoricul. | `notification_db` |
| `payment-service` | 8085 | La închiderea unei licitații cu câștigător, creează plata în Stripe (test mode), primește webhook-ul de confirmare, expune statusul plății. | `payment_db` |

### Comunicarea între servicii

- **Sincron (REST, OpenFeign):** acolo unde răspunsul este necesar imediat. Exemplu: `bidding-service` întreabă `listing-service` dacă licitația este `ACTIVE` și care este prețul minim.
- **Asincron (evenimente, RabbitMQ):** acolo unde serviciile nu trebuie să se aștepte între ele.

| Eveniment | Producător | Consumatori |
|---|---|---|
| `AuctionActivated` | listing-service | notification-service |
| `BidPlaced` | bidding-service | notification-service, listing-service (actualizează prețul curent afișat) |
| `BidderOutbid` | bidding-service | notification-service |
| `AuctionEnded` (cu `winnerId`, `finalPrice`, sau `NO_WINNER`) | listing-service | payment-service, notification-service, bidding-service (blochează alte oferte) |
| `PaymentPending` / `PaymentCompleted` / `PaymentFailed` | payment-service | notification-service, listing-service |

---

## 3. Diagrama arhitecturală

```mermaid
flowchart TB
    subgraph CLIENT["Client"]
        FE["Postman<br/>(client de test: colecție + WebSocket)"]
    end

    subgraph EDGE["Punct de intrare"]
        GW["API Gateway<br/>Spring Cloud Gateway :8080<br/>JWT · CORS · Rate limit · routing lb://"]
    end

    EUR[("Eureka Server<br/>Service Discovery :8761")]

    subgraph SERVICES["Microservicii de business"]
        AUTH["auth-service<br/>:8081"]
        LIST["listing-service<br/>:8082<br/>(ciclul de viață al licitației)"]
        BID["bidding-service<br/>:8083"]
        NOTIF["notification-service<br/>:8084"]
        PAY["payment-service<br/>:8085"]
    end

    MQ{{"RabbitMQ<br/>(evenimente)"}}

    subgraph DATA["Baze de date (PostgreSQL)"]
        DB1[("auth_db")]
        DB2[("listing_db")]
        DB3[("bidding_db")]
        DB4[("notification_db")]
        DB5[("payment_db")]
    end

    STRIPE["Stripe (test mode)<br/>furnizor extern"]

    FE -- "REST /api/**" --> GW
    FE <-- "WebSocket /ws (opțional)" --> GW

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

    BID -- "REST (Feign): stare licitație" --> LIST

    LIST -- "publică" --> MQ
    BID -- "publică" --> MQ
    PAY -- "publică" --> MQ
    MQ -- "consumă" --> NOTIF
    MQ -- "consumă" --> PAY
    MQ -- "consumă" --> BID
    MQ -- "consumă" --> LIST

    AUTH --- DB1
    LIST --- DB2
    BID --- DB3
    NOTIF --- DB4
    PAY --- DB5

    PAY <-- "API + webhook" --> STRIPE
```

**Cum se citește:** clientul (Postman) vorbește doar cu Gateway-ul. Gateway-ul interoghează Eureka ca să afle unde rulează serviciul țintă și îi trimite cererea. Fiecare serviciu scrie doar în propria bază de date. Evenimentele circulă prin RabbitMQ, iar notificările pot fi citite prin REST sau urmărite printr-o conexiune WebSocket.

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
    participant MQ as RabbitMQ
    participant N as notification-service

    B->>GW: POST /api/bids {auctionId, amount} + JWT
    GW->>GW: validează JWT, rate limit
    GW->>BID: forward (descoperit prin Eureka)
    BID->>LIST: GET /auctions/{id} (stare, endTime, preț minim)
    LIST-->>BID: ACTIVE, endTime, currentPrice
    BID->>DB: tranzacție: blochează rândul licitației, compară, inserează oferta
    DB-->>BID: OK (timestamp luat de server)
    BID-->>B: 201 {status: HIGHEST}
    BID->>MQ: BidPlaced + BidderOutbid(ofertantul anterior)
    MQ->>N: evenimente
    N-->>B: notificare salvată (GET /api/notifications) + WebSocket opțional: "ai fost depășit" / preț nou
```

Oferta este acceptată doar dacă licitația este `ACTIVE`, ora serverului este mai mică decât `endTime`, suma depășește oferta curentă cu pasul minim, iar ofertantul nu este vânzătorul. **Ora care contează este întotdeauna cea a serverului, nu a clientului.**

### 4.2 Închiderea licitației și plata

```mermaid
sequenceDiagram
    autonumber
    participant S as Scheduler (listing-service)
    participant LIST as listing-service
    participant BID as bidding-service
    participant MQ as RabbitMQ
    participant PAY as payment-service
    participant ST as Stripe
    participant N as notification-service

    S->>LIST: endTime atins -> ACTIVE → ENDED
    LIST->>BID: GET /bids/{auctionId}/highest
    BID-->>LIST: cea mai mare ofertă validă
    LIST->>LIST: oferta ≥ preț de rezervă? câștigător sau NO_WINNER
    LIST->>MQ: AuctionEnded {winnerId, finalPrice}
    MQ->>PAY: AuctionEnded
    PAY->>ST: creează PaymentIntent
    PAY->>MQ: PaymentPending
    MQ->>N: notifică câștigătorul și vânzătorul
    ST-->>PAY: webhook payment_succeeded
    PAY->>MQ: PaymentCompleted
    MQ->>N: "expediază coletul" către vânzător
```

### 4.3 Ciclul de viață al unei licitații

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED: vânzătorul creează listarea
    SCHEDULED --> ACTIVE: startTime atins
    SCHEDULED --> CANCELLED: anulare (seller/admin)
    ACTIVE --> ENDED: endTime atins
    ACTIVE --> CANCELLED: anulare admin (fraudă)
    ENDED --> [*]
    CANCELLED --> [*]
```

---

## 5. Modelul de date

Schiță inițială (câmpurile se vor rafina în implementare).

**auth_db**
- `users(id, email, password_hash, role, status, created_at)`

**listing_db**
- `auctions(id, seller_id, title, description, start_price, reserve_price, min_increment, start_time, end_time, status, current_price, winner_id, version)`

**bidding_db**
- `bids(id, auction_id, bidder_id, amount, placed_at, status)` — cu index pe `(auction_id, amount DESC, placed_at ASC)`
- `auction_state(auction_id, highest_bid_id, highest_amount, version)` — rândul blocat/versionat la fiecare ofertă

**notification_db**
- `notifications(id, user_id, type, payload, read, created_at)`

**payment_db**
- `payments(id, auction_id, payer_id, seller_id, amount, provider_ref, status, created_at)`

> Referințele între servicii (`seller_id`, `auction_id`) sunt **simple identificatori**, fără foreign key între baze de date diferite.

---

## 6. Tehnologii alese

| Componentă | Tehnologie | Motivație |
|---|---|---|
| Limbaj backend | **Java 21** | Cerința cu Eureka indică ecosistemul Spring Cloud. |
| Framework microservicii | **Spring Boot 3.x** (Web, Data JPA, Validation, Security, Actuator) | Standard pentru microservicii în Java, integrare nativă cu Eureka. |
| Service Discovery | **Spring Cloud Netflix Eureka** | Cerută explicit. |
| API Gateway | **Spring Cloud Gateway** | Cerut explicit; filtre pentru JWT, CORS, rate limiting. |
| Comunicare sincronă | **Spring Cloud OpenFeign** (+ LoadBalancer) | Apeluri REST între servicii după nume logic. |
| Comunicare asincronă | **RabbitMQ** (Spring AMQP) | Evenimente între servicii; decuplează plata și notificările de fluxul ofertei. |
| Timp real către client | **WebSocket simplu** (`WebSocketHandler`, fără STOMP) în `notification-service`, plus REST pentru istoric | Postman are client WebSocket nativ, dar nu STOMP. Fără frontend, REST este calea principală de verificare. |
| Securitate | **Spring Security + JWT** (emis de `auth-service`, validat la Gateway) | Autentificare stateless, roluri. |
| Baze de date | **PostgreSQL 16** (un container, câte o bază per serviciu) | Tranzacții ACID și blocări de rând, necesare pentru ordinea ofertelor. |
| Migrări schemă | **Flyway** | Schema versionată în repository. |
| Plăți | **Stripe** (test mode, Java SDK) | Menționat în cerințe; mod de test, fără bani reali. |
| Containerizare | **Docker + Docker Compose**, build multi-stage per serviciu | Cerut: rulare locală cu o singură comandă. |
| Testare API | **Postman** (colecție + environment, rulate și cu Newman) | Cerut. |
| Testare cod | **JUnit 5, Mockito, Testcontainers** | Teste unitare și de integrare cu PostgreSQL real. |
| Observabilitate | **Spring Actuator + log-uri JSON** (opțional Prometheus + Grafana) | Log-uri pentru oferte, închideri, erori de plată. |
| Build | **Maven** (multi-module) | O singură comandă de build pentru toate serviciile. |
| Control versiuni | **Git + GitHub** (branch-uri per feature, pull request-uri) | Cerut: repository comun. |

---

## 7. Containerizare (Docker Compose)

Toate componentele rulează cu `docker compose up --build`. Fiecare serviciu are propriul `Dockerfile`, iar ordinea de pornire este controlată cu `healthcheck` + `depends_on: condition: service_healthy`.

Schiță `docker-compose.yml`:

```yaml
services:
  postgres:
    image: postgres:16
    environment:
      POSTGRES_USER: auction
      POSTGRES_PASSWORD: ${DB_PASSWORD}
    volumes:
      - ./infra/postgres/init.sql:/docker-entrypoint-initdb.d/init.sql   # creează cele 5 baze
      - pgdata:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U auction"]
      interval: 5s
      retries: 10

  rabbitmq:
    image: rabbitmq:3-management
    ports: ["15672:15672"]
    healthcheck:
      test: ["CMD", "rabbitmq-diagnostics", "-q", "ping"]
      interval: 10s
      retries: 10

  discovery-server:
    build: ./discovery-server
    ports: ["8761:8761"]
    healthcheck:
      test: ["CMD", "curl", "-f", "http://localhost:8761/actuator/health"]
      interval: 10s
      retries: 10

  api-gateway:
    build: ./api-gateway
    ports: ["8080:8080"]
    environment:
      EUREKA_URL: http://discovery-server:8761/eureka
    depends_on:
      discovery-server: { condition: service_healthy }

  auth-service:
    build: ./auth-service
    environment:
      EUREKA_URL: http://discovery-server:8761/eureka
      DB_URL: jdbc:postgresql://postgres:5432/auth_db
    depends_on:
      postgres: { condition: service_healthy }
      discovery-server: { condition: service_healthy }

  # listing-service, bidding-service, notification-service, payment-service
  # urmează același tipar (alt DB_URL, plus RabbitMQ unde e cazul)

volumes:
  pgdata:
```

Reguli: configurația sensibilă (parole, chei Stripe, secretul JWT) stă într-un fișier `.env` **neîncărcat în Git**; în repository există doar `.env.example`. În rețeaua Compose serviciile se văd între ele după numele containerului; din exterior este expus doar Gateway-ul (și, pentru dezvoltare, Eureka și panoul RabbitMQ).

---

## 8. Testare cu Postman

În repository, în `postman/`:

- `Auction-Platform.postman_collection.json` — colecția, organizată pe foldere: **Auth**, **Listings**, **Bidding**, **Payments**, **Admin**.
- `local.postman_environment.json` — variabile: `baseUrl=http://localhost:8080`, `token`, `auctionId`, `bidAmount`.
- Postman este singurul client al aplicației (nu există interfață grafică). Toate cererile merg **prin Gateway**, nu direct la servicii.
- Pentru notificări în timp real se folosește o cerere **WebSocket** din Postman către `ws://localhost:8080/ws/notifications`, deschisă în paralel cu cererile de licitare.
- Scripturile `Tests` din fiecare cerere verifică codul de status și câmpurile din răspuns, și salvează `token` / `auctionId` pentru cererea următoare.
- Un folder **„Flux complet”** rulează secvențial scenariul principal cu Collection Runner (sau Newman în terminal):

1. Înregistrare vânzător → login → salvează token
2. Creare listare (cu `startTime` imediat și `endTime` la câteva zeci de secunde)
3. Înregistrare ofertant 1 și 2 → login
4. Ofertant 1 licitează → așteptat `HIGHEST`
5. Ofertant 2 licitează mai mult → așteptat `HIGHEST`
6. Ofertant 1 licitează mai puțin decât oferta curentă → așteptat `400`
7. Așteaptă expirarea → verifică `ENDED` și `winnerId` corect
8. Verifică `payment.status = PENDING`
9. Verifică `GET /api/notifications` pentru ofertantul depășit și pentru câștigător

Cazuri negative incluse: fără token (`401`), rol greșit (`403`), ofertă după închidere (`409`), vânzătorul licitează la propriul articol (`403`).

---

## 9. Structura repository-ului

```
auction-platform/
├── README.md                      # acest document
├── docker-compose.yml
├── .env.example
├── pom.xml                        # parent Maven (multi-module)
├── discovery-server/
├── api-gateway/
├── auth-service/
├── listing-service/
├── bidding-service/
├── notification-service/
├── payment-service/
├── postman/
│   ├── Auction-Platform.postman_collection.json
│   └── local.postman_environment.json
├── infra/
│   └── postgres/init.sql
└── docs/
    └── diagrame/
```

---

## 10. Împărțirea responsabilităților în echipă

Propunere inițială (de ajustat după numărul final de membri):

| Membru | Responsabilitate principală |
|---|---|
| `<Nume 1>` | Infrastructură: Eureka, Gateway, Docker Compose, CI, auth-service |
| `<Nume 2>` | listing-service (ciclul de viață, scheduler) + Postman |
| `<Nume 3>` | bidding-service (validare, concurență) + teste de concurență |
| `<Nume 4>` | notification-service, payment-service, documentație |

---

## 11. Lista de neclarități

Întrebări, nelămuriri și provocări anticipate, pentru discuția de la laboratorul următor. Cele marcate cu ⭐ ar influența cel mai mult arhitectura.

### A. Cerințe și limitele proiectului

1. ⭐ **Este acceptat RabbitMQ** (mesagerie asincronă) pe lângă Eureka, Gateway și apeluri REST, sau se așteaptă comunicare doar sincronă între servicii? Dacă nu este acceptat, cum tratăm notificările și plata fără să blocăm fluxul ofertei?
2. ⭐ **Câte microservicii sunt așteptate** pentru o echipă de 4 studenți? Cele 5 servicii de business sunt prea multe sau prea puține?
3. ⭐ **Notificările în timp real fără interfață:** este acceptat să le demonstrăm prin REST (`GET /api/notifications`) și printr-o conexiune WebSocket deschisă din Postman, sau se așteaptă altceva pentru cerința „fără refresh”?
4. **Integrarea cu Stripe** este suficientă în test mode, sau acceptați un serviciu de plată simulat (mock)?
5. **Ce înseamnă „pregătit pentru deploy local”**: este suficient `docker compose up`, sau trebuie și build automat (CI) ori imagini publicate?

### B. Docker

6. **Ordinea de pornire:** `depends_on` cu `service_healthy` este suficient pentru Eureka → servicii → Gateway, sau apar și probleme de timp (un serviciu pornește, dar nu este încă înregistrat)? Cum gestionăm asta curat?
7. **Rețeaua:** cum configurăm corect `localhost` vs. numele containerului pentru Eureka, baze de date și RabbitMQ când aceleași servicii rulează și local (din IDE), și în Compose? Profile Spring separate (`local` / `docker`)?
8. **O singură instanță PostgreSQL cu 5 baze** sau 5 containere separate? Primul e mai ușor de rulat, al doilea reflectă mai fidel „database per service”. Care este acceptabil?
9. **Timpul de pornire** al unui sistem cu ~8 containere Java pe un laptop obișnuit: este rezonabil? Memorie limitată per container (`mem_limit`)?
10. **Persistența datelor** la `docker compose down`: păstrăm volumele sau recreăm schema de fiecare dată cu Flyway și date de test?

### C. Eureka

11. **Întârzierea de înregistrare/descoperire** (implicit zeci de secunde până când Gateway-ul vede o instanță nouă): reducem intervalele de heartbeat și cache pentru dezvoltare? Care sunt compromisurile?
12. **Self-preservation mode:** Eureka afișează avertismente și nu elimină instanțe căzute. Îl dezactivăm în dezvoltare?
13. **Eureka este el însuși un singur punct de cădere.** Pentru cerința de High Availability, ne așteptați să rulăm mai multe instanțe Eureka sau doar menționăm limitarea în document?
14. **Demonstrarea scalării:** este suficient să arătăm 2 instanțe ale `bidding-service` înregistrate în Eureka cu load balancing prin Gateway?

### D. API Gateway

15. ⭐ **Unde se validează JWT-ul:** doar la Gateway (serviciile au încredere în el) sau și în fiecare serviciu? Cum protejăm serviciile de apeluri directe care ocolesc Gateway-ul?
16. ⭐ **WebSocket prin Gateway:** Spring Cloud Gateway poate rula conexiuni WebSocket către `notification-service`, dar cum autentificăm conexiunea din Postman (token în antetul handshake-ului sau în query string)? Este suficient WebSocket simplu, fără STOMP?
17. **Rate limiting contra boților:** implementarea standard din Spring Cloud Gateway necesită Redis. Introducem Redis doar pentru asta sau folosim o soluție mai simplă (limitare în memorie, per instanță)?
18. **CORS:** fără frontend, CORS nu mai este necesar pentru Postman. Îl omitem complet din Gateway?
19. **Agregarea răspunsurilor** (ex.: detalii licitație cu istoricul ofertelor): clientul face două cereri separate, sau expunem un endpoint care combină datele din listing și bidding?

### E. Comunicarea între servicii și consistență

20. ⭐ **Ordinea ofertelor la milisecundă:** blocăm rândul licitației în PostgreSQL (`SELECT ... FOR UPDATE`) sau folosim blocare optimistă cu `version`? Care se comportă mai bine când 100 de oferte sosesc în aceeași secundă? Cum **demonstrăm** corectitudinea (test de concurență)?
21. ⭐ **Cine este sursa de adevăr pentru timp?** Scheduler-ul din `listing-service` schimbă starea, dar o ofertă poate sosi la câteva milisecunde după `endTime`, înainte ca starea să fie `ENDED`. Validăm ora direct în `bidding-service` (`now < endTime`) și nu ne bazăm doar pe stare?
22. **Dacă `listing-service` este indisponibil** când `bidding-service` îl apelează sincron, respingem oferta sau folosim o copie locală a datelor licitației (actualizată prin evenimente)? Circuit breaker (Resilience4j) este exagerat pentru proiect?
23. **Livrarea evenimentelor:** dacă salvarea ofertei reușește, dar publicarea în RabbitMQ eșuează (sau invers), apar inconsistențe. Implementăm *outbox pattern* sau acceptăm riscul și îl documentăm?
24. **Idempotență:** dacă `AuctionEnded` este livrat de două ori către `payment-service`, cum evităm o dublă plată? (cheie de idempotență per `auctionId`)
25. **Fluxul de plată eșuat:** dacă plata nu se finalizează într-un termen, trecem la al doilea ofertant sau anulăm vânzarea? Este nevoie de un *saga* simplu sau rămâne în afara scopului?
26. **Închiderea cu mai multe instanțe de `listing-service`:** dacă rulează două instanțe, ambele scheduler-e ar putea închide aceeași licitație. Folosim blocare în baza de date (ex. ShedLock) sau rămânem pe o singură instanță?
27. **Anti-sniping** (prelungirea licitației cu câteva minute dacă sosește o ofertă în ultimele secunde): îl includem sau îl lăsăm în afara scopului? Complică semnificativ regula de închidere.

### F. Securitate și date

28. **Stocarea parolelor și a secretelor:** BCrypt pentru parole; cheile Stripe și secretul JWT prin `.env`. Este suficient pentru nivelul proiectului?
29. **Datele financiare:** nu stocăm date de card (rămân la Stripe); este corectă înțelegerea că „protejarea datelor financiare” se rezolvă astfel?
30. **Rolul Admin:** cum este creat primul administrator (seed la pornire)? Ce operațiuni minime trebuie să poată face?

### G. Testare și observabilitate

31. **Postman în fluxul cu timp:** cum testăm o licitație care se închide singură fără ca testul să dureze minute? (licitații cu durată de 20–30 s în mediul de test; este acceptabil?)
32. **Testarea notificărilor WebSocket** în Postman nu poate fi automatizată în Collection Runner/Newman. Ajunge verificarea prin `GET /api/notifications` în fluxul automat și WebSocket doar manual la demonstrație?
33. **Ce nivel de observabilitate** se așteaptă: log-uri structurate + Actuator sunt suficiente, sau trebuie Prometheus/Grafana sau tracing distribuit (Zipkin)?

### H. Organizare

34. **Un repository (monorepo) sau câte unul per serviciu?** Am ales monorepo pentru simplitate; este ok pentru evaluare?
35. **Ce se evaluează:** numărul de funcționalități implementate, calitatea arhitecturii sau corectitudinea sub concurență? Cum se împarte punctajul?

---

*Document redactat pentru termenul din 23.10.2026. Se actualizează pe parcursul implementării, iar răspunsurile de la laborator vor fi adăugate sub fiecare neclaritate.*
