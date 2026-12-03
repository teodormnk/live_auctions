package com.auction.notification.listing;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.stereotype.Component;

import com.auction.contracts.listing.v1.GetAuctionRequest;
import com.auction.contracts.listing.v1.ListingServiceGrpc;

import io.grpc.StatusRuntimeException;
import lombok.extern.slf4j.Slf4j;

/**
 * Asks listing-service over gRPC (contracts/src/main/proto/listing.proto). The address is the
 * "listing" channel in application.yml. Failures are logged and reported as empty: a missing
 * "new bid" notification is better than blocking the Kafka consumer.
 */
@Slf4j
@Component
public class ListingClient {

    private static final long DEADLINE_SECONDS = 3;

    private final ListingServiceGrpc.ListingServiceBlockingStub listing;

    public ListingClient(GrpcChannelFactory channels) {
        this.listing = ListingServiceGrpc.newBlockingStub(channels.createChannel("listing"));
    }

    public Optional<Long> findSellerId(Long auctionId) {
        try {
            return Optional.of(listing.withDeadlineAfter(DEADLINE_SECONDS, TimeUnit.SECONDS)
                    .getAuction(GetAuctionRequest.newBuilder().setAuctionId(auctionId).build())
                    .getSellerId());
        } catch (StatusRuntimeException e) {
            log.warn("Could not get auction {} from listing-service: {}", auctionId, e.getStatus());
            return Optional.empty();
        }
    }
}
