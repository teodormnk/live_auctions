package com.auction.listing.auction;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.auction.listing.auction.dto.AuctionResponse;
import com.auction.listing.auction.dto.CreateAuctionRequest;
import com.auction.listing.common.Caller;
import com.auction.listing.common.Role;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auctions")
@RequiredArgsConstructor
public class AuctionController {

    private final AuctionService auctionService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AuctionResponse create(@Valid @RequestBody CreateAuctionRequest request,
                                  @RequestHeader(Caller.USER_ID_HEADER) Long userId,
                                  @RequestHeader(Caller.USER_ROLE_HEADER) Role role) {
        return auctionService.create(request, new Caller(userId, role));
    }

    @GetMapping("/{id}")
    public AuctionResponse get(@PathVariable Long id) {
        return auctionService.get(id);
    }

    @GetMapping
    public List<AuctionResponse> list(@RequestParam(required = false) AuctionStatus status) {
        return auctionService.list(status);
    }

    @PatchMapping("/{id}/cancel")
    public AuctionResponse cancel(@PathVariable Long id,
                                  @RequestHeader(Caller.USER_ID_HEADER) Long userId,
                                  @RequestHeader(Caller.USER_ROLE_HEADER) Role role) {
        return auctionService.cancel(id, new Caller(userId, role));
    }
}
