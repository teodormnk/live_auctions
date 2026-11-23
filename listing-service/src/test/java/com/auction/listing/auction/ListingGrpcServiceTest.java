package com.auction.listing.auction;

import static com.auction.listing.auction.AuctionFixtures.auction;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.grpc.client.GrpcChannelFactory;

import com.auction.contracts.listing.v1.AuctionInfo;
import com.auction.contracts.listing.v1.GetAuctionRequest;
import com.auction.contracts.listing.v1.ListingServiceGrpc;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;

/** GetAuction as bidding-service will call it: real gRPC server and client (in memory), real database. */
class ListingGrpcServiceTest extends AbstractIntegrationTest {

    @Autowired
    GrpcChannelFactory channels;

    private ListingServiceGrpc.ListingServiceBlockingStub listing;

    @BeforeEach
    void connect() {
        listing = ListingServiceGrpc.newBlockingStub(channels.createChannel("listing"));
    }

    @Test
    void returnsTheAuction() {
        Auction saved = repository.save(auction(null, AuctionStatus.ACTIVE, T0, T0.plus(Duration.ofMillis(600_250))));

        AuctionInfo info = listing.getAuction(GetAuctionRequest.newBuilder().setAuctionId(saved.getId()).build());

        assertThat(info.getAuctionId()).isEqualTo(saved.getId());
        assertThat(info.getSellerId()).isEqualTo(AuctionFixtures.SELLER_ID);
        assertThat(info.getStatus()).isEqualTo(com.auction.contracts.listing.v1.AuctionStatus.ACTIVE);
        assertThat(info.getStartPrice()).isEqualTo("100.00");
        assertThat(info.getReservePrice()).isEqualTo("150.00");
        assertThat(info.getMinIncrement()).isEqualTo("5.00");
        assertThat(info.getCurrentPrice()).isEqualTo("100.00");
        assertThat(info.getStartTime().getSeconds()).isEqualTo(T0.getEpochSecond());
        // 10 minutes and 250 ms after T0: sub-second precision survives the trip
        assertThat(info.getEndTime().getSeconds()).isEqualTo(T0.getEpochSecond() + 600);
        assertThat(info.getEndTime().getNanos()).isEqualTo(250_000_000);
    }

    @Test
    void unknownAuctionIsNotFound() {
        assertThatThrownBy(() -> listing.getAuction(GetAuctionRequest.newBuilder().setAuctionId(999).build()))
                .isInstanceOfSatisfying(StatusRuntimeException.class, e -> {
                    assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.NOT_FOUND);
                    assertThat(e.getStatus().getDescription()).contains("999");
                });
    }
}
