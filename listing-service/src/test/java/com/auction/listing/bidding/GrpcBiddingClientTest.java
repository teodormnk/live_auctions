package com.auction.listing.bidding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.grpc.client.GrpcChannelFactory;

import com.auction.contracts.bidding.v1.BiddingServiceGrpc;
import com.auction.contracts.bidding.v1.GetHighestBidRequest;
import com.auction.contracts.bidding.v1.HighestBidReply;

import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;

/**
 * The client against a fake bidding-service that follows bidding.proto,
 * running in memory (no ports, no Spring context).
 */
class GrpcBiddingClientTest {

    private Server server;
    private ManagedChannel channel;

    @AfterEach
    void stop() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    void returnsTheHighestBid() throws Exception {
        GrpcBiddingClient client = clientFor(request -> HighestBidReply.newBuilder()
                .setFound(true).setBidderId(42).setAmount("180.50").build());

        assertThat(client.findHighestBid(1L)).contains(new HighestBid(42L, new BigDecimal("180.50")));
    }

    @Test
    void noBidsIsEmpty() throws Exception {
        GrpcBiddingClient client = clientFor(request -> HighestBidReply.newBuilder().setFound(false).build());

        assertThat(client.findHighestBid(1L)).isEqualTo(Optional.empty());
    }

    @Test
    void sendsTheAuctionId() throws Exception {
        long[] received = new long[1];
        GrpcBiddingClient client = clientFor(request -> {
            received[0] = request.getAuctionId();
            return HighestBidReply.newBuilder().setFound(false).build();
        });

        client.findHighestBid(77L);
        assertThat(received[0]).isEqualTo(77L);
    }

    // AuctionLifecycleService relies on this: the exception keeps the auction ACTIVE for a retry
    @Test
    void biddingServiceErrorsAreThrown() throws Exception {
        GrpcBiddingClient client = clientFor(request -> {
            throw Status.UNAVAILABLE.withDescription("bidding-service is restarting").asRuntimeException();
        });

        assertThatThrownBy(() -> client.findHighestBid(1L))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.UNAVAILABLE));
    }

    private GrpcBiddingClient clientFor(Function<GetHighestBidRequest, HighestBidReply> handler) throws Exception {
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor()
                .addService(new BiddingServiceGrpc.BiddingServiceImplBase() {
                    @Override
                    public void getHighestBid(GetHighestBidRequest request, StreamObserver<HighestBidReply> response) {
                        try {
                            response.onNext(handler.apply(request));
                            response.onCompleted();
                        } catch (StatusRuntimeException e) {
                            response.onError(e);
                        }
                    }
                })
                .build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();

        GrpcChannelFactory channels = mock(GrpcChannelFactory.class);
        when(channels.createChannel("bidding")).thenReturn(channel);
        return new GrpcBiddingClient(channels);
    }
}
