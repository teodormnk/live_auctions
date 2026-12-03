package com.auction.bidding.grpc;

import org.springframework.stereotype.Service;

import com.auction.bidding.bid.BidService;
import com.auction.contracts.bidding.v1.BiddingServiceGrpc;
import com.auction.contracts.bidding.v1.GetHighestBidRequest;
import com.auction.contracts.bidding.v1.HighestBidReply;

import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;

/** Server side of contracts/.../bidding.proto. Spring gRPC registers it on port 9083. */
@Service
@RequiredArgsConstructor
public class BiddingGrpcService extends BiddingServiceGrpc.BiddingServiceImplBase {

    private final BidService bidService;

    @Override
    public void getHighestBid(GetHighestBidRequest request, StreamObserver<HighestBidReply> response) {
        HighestBidReply reply = bidService.findHighest(request.getAuctionId())
                .map(h -> HighestBidReply.newBuilder()
                        .setFound(true)
                        .setBidderId(h.bidderId())
                        .setAmount(h.amount().toPlainString())   // "180.00", never "1.8E+2"
                        .build())
                .orElseGet(() -> HighestBidReply.newBuilder().setFound(false).build());
        response.onNext(reply);
        response.onCompleted();
    }
}