package com.auction.bidding.listing;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "listing-service")
public interface ListingClient {
    @GetMapping("/api/auctions/{id}")
    AuctionSnapshot getAuction(@PathVariable("id") Long id);
}
