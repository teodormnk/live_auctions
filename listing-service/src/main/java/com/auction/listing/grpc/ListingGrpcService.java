package com.auction.listing.grpc;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.stereotype.Service;

import com.auction.contracts.listing.v1.AuctionInfo;
import com.auction.contracts.listing.v1.AuctionStatus;
import com.auction.contracts.listing.v1.GetAuctionRequest;
import com.auction.contracts.listing.v1.ListingServiceGrpc;
import com.auction.listing.auction.AuctionService;
import com.auction.listing.auction.dto.AuctionResponse;
import com.auction.listing.common.NotFoundException;
import com.google.protobuf.Timestamp;

import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import lombok.RequiredArgsConstructor;

/**
 * gRPC server side of contracts/src/main/proto/listing.proto, for other services
 * (bidding-service checks an auction before accepting a bid). Spring gRPC registers it
 * automatically on the gRPC port (9082).
 */
@Service
@RequiredArgsConstructor
public class ListingGrpcService extends ListingServiceGrpc.ListingServiceImplBase {

    private final AuctionService auctionService;

    @Override
    public void getAuction(GetAuctionRequest request, StreamObserver<AuctionInfo> response) {
        AuctionResponse auction;
        try {
            auction = auctionService.get(request.getAuctionId());
        } catch (NotFoundException e) {
            response.onError(Status.NOT_FOUND.withDescription(e.getMessage()).asRuntimeException());
            return;
        }
        response.onNext(toProto(auction));
        response.onCompleted();
    }

    private static AuctionInfo toProto(AuctionResponse a) {
        return AuctionInfo.newBuilder()
                .setAuctionId(a.id())
                .setSellerId(a.sellerId())
                .setStatus(AuctionStatus.valueOf(a.status().name()))
                .setStartPrice(money(a.startPrice()))
                .setReservePrice(money(a.reservePrice()))
                .setMinIncrement(money(a.minIncrement()))
                .setStartTime(timestamp(a.startTime()))
                .setEndTime(timestamp(a.endTime()))
                .setCurrentPrice(money(a.currentPrice()))
                .build();
    }

    // toPlainString: never "1E+2", always "100.00"
    private static String money(BigDecimal value) {
        return value.toPlainString();
    }

    private static Timestamp timestamp(Instant instant) {
        return Timestamp.newBuilder().setSeconds(instant.getEpochSecond()).setNanos(instant.getNano()).build();
    }
}
