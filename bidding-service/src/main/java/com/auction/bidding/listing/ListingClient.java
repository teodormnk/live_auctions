package com.auction.bidding.listing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.stereotype.Component;

import com.auction.contracts.listing.v1.AuctionInfo;
import com.auction.contracts.listing.v1.GetAuctionRequest;
import com.auction.contracts.listing.v1.ListingServiceGrpc;
import com.google.protobuf.Timestamp;

/** Calls listing-service over gRPC to retrieve the state needed to validate a bid. */
@Component
public class ListingClient {
    private static final long DEADLINE_SECONDS = 3;

    private final ListingServiceGrpc.ListingServiceBlockingStub listing;

    public ListingClient(GrpcChannelFactory channels) {
        this.listing = ListingServiceGrpc.newBlockingStub(channels.createChannel("listing"));
    }

    public AuctionSnapshot getAuction(Long id) {
        AuctionInfo auction = listing.withDeadlineAfter(DEADLINE_SECONDS, TimeUnit.SECONDS)
                .getAuction(GetAuctionRequest.newBuilder().setAuctionId(id).build());

        return new AuctionSnapshot(
                auction.getAuctionId(),
                auction.getSellerId(),
                auction.getStatus().name(),
                new BigDecimal(auction.getStartPrice()),
                new BigDecimal(auction.getReservePrice()),
                new BigDecimal(auction.getMinIncrement()),
                toInstant(auction.getStartTime()),
                toInstant(auction.getEndTime()),
                new BigDecimal(auction.getCurrentPrice()));
    }

    private static Instant toInstant(Timestamp timestamp) {
        return Instant.ofEpochSecond(timestamp.getSeconds(), timestamp.getNanos());
    }
}