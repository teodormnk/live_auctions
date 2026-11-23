package com.auction.listing.auction;

import java.util.List;

import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.graphql.data.method.annotation.QueryMapping;
import org.springframework.stereotype.Controller;

import com.auction.listing.auction.dto.AuctionResponse;
import com.auction.listing.auction.dto.CreateAuctionRequest;
import com.auction.listing.common.Caller;
import com.auction.listing.graphql.CallerHeadersInterceptor;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/** The client API, see resources/graphql/auction.graphqls. All rules live in AuctionService. */
@Controller
@RequiredArgsConstructor
public class AuctionGraphQlController {

    private final AuctionService auctionService;

    @QueryMapping
    public AuctionResponse auction(@Argument Long id) {
        return auctionService.get(id);
    }

    @QueryMapping
    public List<AuctionResponse> auctions(@Argument AuctionStatus status) {
        return auctionService.list(status);
    }

    @MutationMapping
    public AuctionResponse createAuction(
            @Argument @Valid CreateAuctionRequest input,
            @ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
            @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return auctionService.create(input, Caller.fromHeaders(userId, role));
    }

    @MutationMapping
    public AuctionResponse cancelAuction(
            @Argument Long id,
            @ContextValue(name = CallerHeadersInterceptor.USER_ID, required = false) String userId,
            @ContextValue(name = CallerHeadersInterceptor.USER_ROLE, required = false) String role) {
        return auctionService.cancel(id, Caller.fromHeaders(userId, role));
    }
}
