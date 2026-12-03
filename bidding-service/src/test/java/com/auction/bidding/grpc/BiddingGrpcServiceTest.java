package com.auction.bidding.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.auction.bidding.bid.BidService;
import com.auction.bidding.bid.dto.HighestBidResponse;
import com.auction.contracts.bidding.v1.GetHighestBidRequest;
import com.auction.contracts.bidding.v1.HighestBidReply;

import io.grpc.stub.StreamObserver;

@ExtendWith(MockitoExtension.class)
class BiddingGrpcServiceTest {

    @Mock
    private BidService bidService;

    private BiddingGrpcService grpcService;

    @BeforeEach
    void setUp() {
        grpcService = new BiddingGrpcService(bidService);
    }

    @Test
    void returnsHighestBidWhenOneExists() {
        when(bidService.findHighest(42L))
                .thenReturn(Optional.of(new HighestBidResponse(7L, new BigDecimal("180.00"))));
        RecordingObserver observer = new RecordingObserver();

        grpcService.getHighestBid(request(42L), observer);

        assertThat(observer.value.getFound()).isTrue();
        assertThat(observer.value.getBidderId()).isEqualTo(7L);
        assertThat(observer.value.getAmount()).isEqualTo("180.00");
        assertThat(observer.completed).isTrue();
        assertThat(observer.error).isNull();
        verify(bidService).findHighest(42L);
    }

    @Test
    void returnsFoundFalseWhenAuctionHasNoBids() {
        when(bidService.findHighest(42L)).thenReturn(Optional.empty());
        RecordingObserver observer = new RecordingObserver();

        grpcService.getHighestBid(request(42L), observer);

        assertThat(observer.value.getFound()).isFalse();
        assertThat(observer.value.getBidderId()).isZero();
        assertThat(observer.value.getAmount()).isEmpty();
        assertThat(observer.completed).isTrue();
        assertThat(observer.error).isNull();
        verify(bidService).findHighest(42L);
    }

    private static GetHighestBidRequest request(long auctionId) {
        return GetHighestBidRequest.newBuilder().setAuctionId(auctionId).build();
    }

    private static final class RecordingObserver implements StreamObserver<HighestBidReply> {
        private HighestBidReply value;
        private Throwable error;
        private boolean completed;

        @Override
        public void onNext(HighestBidReply value) {
            this.value = value;
        }

        @Override
        public void onError(Throwable error) {
            this.error = error;
        }

        @Override
        public void onCompleted() {
            this.completed = true;
        }
    }
}
