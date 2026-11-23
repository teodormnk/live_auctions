package com.auction.bidding.bid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.auction.bidding.bid.dto.BidResponse;
import com.auction.bidding.bid.dto.HighestBidResponse;
import com.auction.bidding.bid.dto.PlaceBidRequest;
import com.auction.bidding.common.Caller;
import com.auction.bidding.common.Role;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class BidController {
    private final BidService bidService;

    @PostMapping("/api/bids")
    @ResponseStatus(HttpStatus.CREATED)
    public BidResponse place(@Valid @RequestBody PlaceBidRequest request,
                             @RequestHeader(Caller.USER_ID_HEADER) Long userId,
                             @RequestHeader(Caller.USER_ROLE_HEADER) Role role) {
        return bidService.place(request, new Caller(userId, role));
    }

    @GetMapping("/api/bids/{auctionId}/highest")
    public HighestBidResponse highest(@PathVariable Long auctionId) {
        return bidService.highest(auctionId);
    }
}
