package com.auction.bidding.graphql;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import com.auction.bidding.bid.BidService;
import com.auction.bidding.bid.dto.BidResponse;
import com.auction.bidding.bid.dto.HighestBidResponse;
import com.auction.bidding.bid.dto.PlaceBidRequest;
import com.auction.bidding.common.Caller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class BidGraphQlController {
    private final BidService bidService;

    @QueryMapping
    public HighestBidResponse highestBid(@Argument Long auctionId) {
        return bidService.highest(auctionId);
    }

    @MutationMapping
    public BidResponse placeBid(
            @Argument @Valid PlaceBidRequest input,
            @ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
            @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return bidService.place(input, Caller.fromHeaders(userId, role));
    }
}
