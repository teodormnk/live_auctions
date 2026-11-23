package com.auction.listing.bidding;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.grpc.client.GrpcChannelFactory;
import org.springframework.stereotype.Component;

import com.auction.contracts.bidding.v1.BiddingServiceGrpc;
import com.auction.contracts.bidding.v1.GetHighestBidRequest;
import com.auction.contracts.bidding.v1.HighestBidReply;

/**
 * Asks bidding-service over gRPC (contracts/src/main/proto/bidding.proto). The address is the
 * "bidding" channel in application.yml. Any gRPC failure (bidding-service down, timeout) is
 * thrown on, so AuctionLifecycleService keeps the auction ACTIVE and retries on the next run.
 */
@Component
@ConditionalOnProperty(name = "listing.bidding.client", havingValue = "grpc")
public class GrpcBiddingClient implements BiddingClient {

    // Short, so a slow bidding-service doesn't hold up the scheduler for long
    private static final long DEADLINE_SECONDS = 3;

    private final BiddingServiceGrpc.BiddingServiceBlockingStub bidding;

    public GrpcBiddingClient(GrpcChannelFactory channels) {
        this.bidding = BiddingServiceGrpc.newBlockingStub(channels.createChannel("bidding"));
    }

    @Override
    public Optional<HighestBid> findHighestBid(Long auctionId) {
        HighestBidReply reply = bidding.withDeadlineAfter(DEADLINE_SECONDS, TimeUnit.SECONDS)
                .getHighestBid(GetHighestBidRequest.newBuilder().setAuctionId(auctionId).build());
        if (!reply.getFound()) {
            return Optional.empty();
        }
        return Optional.of(new HighestBid(reply.getBidderId(), new BigDecimal(reply.getAmount())));
    }
}
