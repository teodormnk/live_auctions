package com.auction.bidding.listing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.stereotype.Component;

import com.auction.bidding.common.HttpExceptions;
import com.auction.contracts.listing.v1.AuctionInfo;
import com.auction.contracts.listing.v1.GetAuctionRequest;
import com.auction.contracts.listing.v1.ListingServiceGrpc;
import com.google.protobuf.Timestamp;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;

/** Calls listing-service over gRPC to retrieve the state needed to validate a bid. */
@Component
public class ListingClient {
    private static final long DEADLINE_SECONDS = 3;

    private final ListingServiceGrpc.ListingServiceBlockingStub listing;

    public ListingClient(GrpcChannelFactory channels) {
        this.listing = ListingServiceGrpc.newBlockingStub(channels.createChannel("listing"));
    }

    public AuctionSnapshot getAuction(Long id) {
        AuctionInfo auction;
        try {
            auction = listing.withDeadlineAfter(DEADLINE_SECONDS, TimeUnit.SECONDS)
                    .getAuction(GetAuctionRequest.newBuilder().setAuctionId(id).build());
        } catch (StatusRuntimeException e) {
            if (e.getStatus().getCode() == Status.Code.NOT_FOUND) {
                throw HttpExceptions.notFound("Auction not found");
            }
            throw HttpExceptions.badGateway("Listing service is unavailable");
        }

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