package com.auction.listing.bidding;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import feign.FeignException;

@Component
@ConditionalOnProperty(name = "listing.bidding.client", havingValue = "feign")
public class FeignBiddingClient implements BiddingClient {
    private final HighestBidApi api;

    public FeignBiddingClient(HighestBidApi api) {
        this.api = api;
    }

    @Override
    public Optional<HighestBid> findHighestBid(Long auctionId) {
        try {
            HighestBidResponse response = api.findHighest(auctionId);
            return Optional.of(new HighestBid(response.bidderId(), response.amount()));
        } catch (FeignException.NotFound e) {
            return Optional.empty();
        }
    }

    @FeignClient(name = "bidding-service")
    interface HighestBidApi {
        @GetMapping("/api/bids/{auctionId}/highest")
        HighestBidResponse findHighest(@PathVariable("auctionId") Long auctionId);
    }

    private record HighestBidResponse(Long bidderId, java.math.BigDecimal amount) {
    }
}
