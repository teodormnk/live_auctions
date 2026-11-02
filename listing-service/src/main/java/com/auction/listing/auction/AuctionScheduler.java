package com.auction.listing.auction;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Runs the lifecycle every second. fixedDelay (not fixedRate) waits for the previous run
 * to finish, so runs never overlap inside one instance; overlap between instances is
 * handled by the conditional UPDATEs in AuctionLifecycleService.
 * Tests can turn it off with listing.scheduler.enabled=false and call the service directly.
 */
@Component
@ConditionalOnProperty(name = "listing.scheduler.enabled", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class AuctionScheduler {

    private final AuctionLifecycleService lifecycleService;

    @Scheduled(fixedDelay = 1000)
    public void run() {
        // Activate first, so an auction whose start and end both passed (e.g. the service
        // was down) goes SCHEDULED -> ACTIVE -> ENDED in a single run
        lifecycleService.activateDueAuctions();
        lifecycleService.closeDueAuctions();
    }
}
