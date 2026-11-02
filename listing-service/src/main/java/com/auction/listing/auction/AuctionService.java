package com.auction.listing.auction;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.auction.listing.auction.dto.AuctionResponse;
import com.auction.listing.auction.dto.CreateAuctionRequest;
import com.auction.listing.common.Caller;
import com.auction.listing.common.ConflictException;
import com.auction.listing.common.ForbiddenException;
import com.auction.listing.common.NotFoundException;
import com.auction.listing.common.Role;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuctionService {

    private final AuctionRepository repository;
    private final AuctionValidator validator;
    private final Clock clock;

    @Transactional
    public AuctionResponse create(CreateAuctionRequest request, Caller caller) {
        if (caller.role() != Role.SELLER) {
            throw new ForbiddenException("Only sellers can create auctions");
        }
        validator.validateNew(request);

        Auction auction = new Auction();
        auction.setSellerId(caller.userId());
        auction.setTitle(request.title());
        auction.setDescription(request.description());
        auction.setStartPrice(money(request.startPrice()));
        auction.setReservePrice(money(request.reservePrice()));
        auction.setMinIncrement(money(request.minIncrement()));
        auction.setStartTime(request.startTime());
        auction.setEndTime(request.endTime());
        auction.setStatus(AuctionStatus.SCHEDULED);
        auction.setCurrentPrice(money(request.startPrice()));
        // Postgres keeps microseconds; truncating makes the POST response match later GETs
        auction.setCreatedAt(clock.instant().truncatedTo(ChronoUnit.MICROS));

        return AuctionResponse.from(repository.save(auction));
    }

    @Transactional(readOnly = true)
    public AuctionResponse get(Long id) {
        return AuctionResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public List<AuctionResponse> list(AuctionStatus status) {
        List<Auction> auctions = status == null
                ? repository.findAllByOrderByStartTimeAsc()
                : repository.findByStatusOrderByStartTimeAsc(status);
        return auctions.stream().map(AuctionResponse::from).toList();
    }

    /**
     * The seller may cancel only before the auction starts; an admin may also cancel
     * an active one (fraud case). Ended or cancelled auctions cannot be cancelled.
     */
    @Transactional
    public AuctionResponse cancel(Long id, Caller caller) {
        Auction auction = find(id);

        boolean isSeller = auction.getSellerId().equals(caller.userId());
        if (!isSeller && !caller.isAdmin()) {
            throw new ForbiddenException("Only the seller or an admin can cancel this auction");
        }

        AuctionStatus current = auction.getStatus();
        switch (current) {
            case ENDED, CANCELLED -> throw new ConflictException("Auction is already " + current);
            case ACTIVE -> {
                if (!caller.isAdmin()) {
                    throw new ForbiddenException("Only an admin can cancel an active auction");
                }
            }
            case SCHEDULED -> { }
        }

        // The scheduler may have moved the auction on since we read it; then nothing is updated.
        if (repository.updateStatus(id, current, AuctionStatus.CANCELLED) == 0) {
            throw new ConflictException("Auction status changed while cancelling, please retry");
        }
        return AuctionResponse.from(find(id));
    }

    // @Digits already limits input to 2 decimals, so this never rounds
    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2);
    }

    private Auction find(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Auction " + id + " not found"));
    }
}
