package com.auction.listing.auction;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.auction.listing.auction.dto.CreateAuctionRequest;
import com.auction.listing.common.InvalidRequestException;

import lombok.RequiredArgsConstructor;

/** Rules that span several fields or depend on the current time. */
@Component
@RequiredArgsConstructor
public class AuctionValidator {

    private final Clock clock;

    public void validateNew(CreateAuctionRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();

        if (request.startTime().isBefore(clock.instant())) {
            errors.put("startTime", "must not be in the past");
        }
        if (!request.endTime().isAfter(request.startTime())) {
            errors.put("endTime", "must be after startTime");
        }
        if (request.reservePrice().compareTo(request.startPrice()) < 0) {
            errors.put("reservePrice", "must be greater than or equal to startPrice");
        }

        if (!errors.isEmpty()) {
            throw new InvalidRequestException(errors);
        }
    }
}
