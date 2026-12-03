package com.auction.bidding.bid;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.auction.bidding.bid.dto.BidResponse;
import com.auction.bidding.bid.dto.HighestBidResponse;
import com.auction.bidding.bid.dto.PlaceBidRequest;
import com.auction.bidding.common.Caller;
import com.auction.bidding.common.HttpExceptions;
import com.auction.bidding.common.Role;
import com.auction.bidding.events.BidPlaced;
import com.auction.bidding.events.BidderOutbid;
import com.auction.bidding.events.BiddingEventPublisher;
import com.auction.bidding.listing.AuctionSnapshot;
import com.auction.bidding.listing.ListingClient;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class BidService {
    private final BidRepository bidRepository;
    private final AuctionStateRepository stateRepository;
    private final ListingClient listingClient;
    private final BiddingEventPublisher eventPublisher;
    private final Clock clock;

    @Transactional
    public BidResponse place(PlaceBidRequest request, Caller caller) {
        if (caller.role() != Role.BUYER) {
            throw HttpExceptions.forbidden("Only buyers can place bids");
        }

        AuctionSnapshot auction = listingClient.getAuction(request.auctionId());
        Instant now = clock.instant();

        if (!"ACTIVE".equals(auction.status())) {
            throw HttpExceptions.conflict("Auction is not active");
        }
        if (!now.isBefore(auction.endTime())) {
            throw HttpExceptions.conflict("Auction is already closed");
        }
        if (auction.sellerId().equals(caller.userId())) {
            throw HttpExceptions.forbidden("Seller cannot bid on their own auction");
        }

        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                BidResult result = placeInTransaction(request, caller, auction, now);
                Bid bid = result.bid();
                eventPublisher.publish(new BidPlaced(bid.getAuctionId(), bid.getBidderId(),
                        bid.getAmount(), bid.getPlacedAt()));
                if (result.previousBidderId() != null
                        && !result.previousBidderId().equals(caller.userId())) {
                    eventPublisher.publish(new BidderOutbid(bid.getAuctionId(),
                            result.previousBidderId(), caller.userId(), bid.getAmount()));
                }
                return new BidResponse(bid.getId(), bid.getAuctionId(), bid.getBidderId(),
                        bid.getAmount(), bid.getPlacedAt(), bid.getStatus());
            } catch (DataIntegrityViolationException e) {
                if (attempt == 2) {
                    throw HttpExceptions.conflict("Auction changed while placing bid, please retry");
                }
            }
        }
        throw HttpExceptions.conflict("Auction changed while placing bid, please retry");
    }

    @Transactional
    public BidResult placeInTransaction(PlaceBidRequest request, Caller caller,
                                        AuctionSnapshot auction, Instant now) {
        AuctionState state = stateRepository.findByAuctionIdForUpdate(request.auctionId())
                .orElseGet(() -> newAuctionState(request.auctionId()));

        if (state.isEnded()) {
            throw HttpExceptions.conflict("Auction is already closed");
        }

        BigDecimal baseline = state.getHighestAmount() != null
                ? state.getHighestAmount()
                : auction.currentPrice().setScale(2);
        BigDecimal minimum = baseline.add(auction.minIncrement()).setScale(2);
        BigDecimal amount = request.amount().setScale(2);

        if (amount.compareTo(minimum) < 0) {
            throw HttpExceptions.badRequest("Bid must be at least " + minimum);
        }

        Long previousBidderId = null;
        if (state.getHighestBidId() != null) {
            Bid previous = bidRepository.findById(state.getHighestBidId()).orElse(null);
            if (previous != null) {
                previousBidderId = previous.getBidderId();
                previous.setStatus(BidStatus.OUTBID);
                bidRepository.updateStatus(previous.getId(), BidStatus.OUTBID);
            }
        }

        Bid bid = new Bid();
        bid.setAuctionId(request.auctionId());
        bid.setBidderId(caller.userId());
        bid.setAmount(amount);
        bid.setPlacedAt(now);
        bid.setStatus(BidStatus.HIGHEST);
        bid = bidRepository.saveAndFlush(bid);

        state.setHighestBidId(bid.getId());
        state.setHighestAmount(amount);
        stateRepository.saveAndFlush(state);

        return new BidResult(bid, previousBidderId);
    }

    @Transactional
    public void markEnded(Long auctionId) {
        AuctionState state = stateRepository.findById(auctionId).orElseGet(() -> newAuctionState(auctionId));
        state.setEnded(true);
        stateRepository.save(state);
    }

    @Transactional(readOnly = true)
    public Optional<HighestBidResponse> findHighest(Long auctionId) {
        return bidRepository.findTopByAuctionIdOrderByAmountDescPlacedAtAsc(auctionId)
                .map(bid -> new HighestBidResponse(bid.getBidderId(), bid.getAmount()));
    }

    @Transactional(readOnly = true)
    public HighestBidResponse highest(Long auctionId) {
        return findHighest(auctionId).orElseThrow(() -> HttpExceptions.notFound("No bids found"));
    }

    private AuctionState newAuctionState(Long auctionId) {
        AuctionState state = new AuctionState();
        state.setAuctionId(auctionId);
        state.setEnded(false);
        return state;
    }

    public record BidResult(Bid bid, Long previousBidderId) {
    }
}
