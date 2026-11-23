# contracts

gRPC contracts between the services. The `.proto` files in `src/main/proto` are the source of truth;
Maven generates the Java classes from them at build time (messages, blocking/async stubs, and
`*ImplBase` classes to extend on the server side).

| File | Service | Served by | Port (Docker host name) | Called by |
|---|---|---|---|---|
| `listing.proto` | `ListingService.GetAuction` | listing-service | 9082 (`listing-service:9082`) | bidding-service, to validate a bid |
| `bidding.proto` | `BiddingService.GetHighestBid` | bidding-service | 9083 (`bidding-service:9083`) | listing-service, when an auction ends |

`bidding.proto` is a **proposal** from listing-service: the bidding-service owner should confirm or
change it, and listing-service will follow.

Conventions:
- gRPC port = HTTP port + 1000.
- Money is a decimal string (`"180.00"`, read it with `new BigDecimal(...)`): protobuf has no decimal type, and `double` loses cents.
- Times are `google.protobuf.Timestamp`.
- Errors are gRPC status codes, e.g. `NOT_FOUND` for an unknown auction.
- Calls between containers use the service name (`static://listing-service:9082`), not Eureka.
- Change a `.proto` only together with the owners of both sides. Never reuse or renumber a field
  number; add new fields with new numbers.

## Using it from a service

The versions come from the root `pom.xml` (Spring gRPC 0.12.0, the line for Spring Boot 3.5).

```xml
<dependency>
    <groupId>com.auction</groupId>
    <artifactId>contracts</artifactId>
</dependency>
<!-- server side (implement a service) -->
<dependency>
    <groupId>org.springframework.grpc</groupId>
    <artifactId>spring-grpc-server-spring-boot-starter</artifactId>
</dependency>
<!-- client side (call another service) -->
<dependency>
    <groupId>org.springframework.grpc</groupId>
    <artifactId>spring-grpc-client-spring-boot-starter</artifactId>
</dependency>
```

```yaml
spring:
  grpc:
    server:
      port: 9083
      servlet:
        enabled: false   # own Netty port instead of running inside Tomcat
    client:
      channels:
        listing:
          address: ${LISTING_GRPC_ADDRESS:static://localhost:9082}   # static://listing-service:9082 in Docker
```

**Server**: a Spring bean that extends the generated base class is registered automatically:

```java
@Service
public class BiddingGrpcService extends BiddingServiceGrpc.BiddingServiceImplBase {
    @Override
    public void getHighestBid(GetHighestBidRequest request, StreamObserver<HighestBidReply> response) {
        // ... look up the highest bid ...
        response.onNext(HighestBidReply.newBuilder().setFound(false).build());   // or found=true + bidderId + amount
        response.onCompleted();
    }
}
```

**Client**:

```java
@Component
public class ListingClient {
    private final ListingServiceGrpc.ListingServiceBlockingStub listing;

    public ListingClient(GrpcChannelFactory channels) {
        this.listing = ListingServiceGrpc.newBlockingStub(channels.createChannel("listing"));
    }

    public AuctionInfo getAuction(long id) {
        // throws StatusRuntimeException, e.g. NOT_FOUND or UNAVAILABLE
        return listing.withDeadlineAfter(3, TimeUnit.SECONDS)
                .getAuction(GetAuctionRequest.newBuilder().setAuctionId(id).build());
    }
}
```

Building: from the repo root, `mvn -pl <your-service> -am package` builds `contracts` first.
To run a single module directly, install the contracts once with `mvn -pl contracts install`.
In a Dockerfile, copy `contracts/pom.xml` (every service, because the root pom lists the module) and
`contracts/src` (only services that depend on it). `listing-service/Dockerfile` shows both.
