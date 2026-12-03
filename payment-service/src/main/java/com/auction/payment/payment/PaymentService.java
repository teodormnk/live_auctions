package com.auction.payment.payment;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;

import com.auction.payment.common.Caller;
import com.auction.payment.common.ConflictException;
import com.auction.payment.common.ForbiddenException;
import com.auction.payment.common.NotFoundException;
import com.auction.payment.events.AuctionEnded;
import com.auction.payment.events.PaymentEventPublisher;
import com.auction.payment.provider.ChargeResult;
import com.auction.payment.provider.PaymentProperties;
import com.auction.payment.provider.PaymentProvider;
import com.auction.payment.provider.ProviderUnavailableException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * The payment lifecycle: PENDING when the auction is sold, then COMPLETED, or FAILED (the winner can
 * retry). Each change is saved first and published to Kafka after, so notification-service is told.
 * The methods are deliberately not one big transaction: the provider (Stripe) is called outside it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository repository;
    private final PaymentProvider provider;
    private final PaymentEventPublisher events;
    private final PaymentProperties properties;
    private final Clock clock;

    /**
     * Called for auction.ended with outcome SOLD. Idempotent: a redelivered event finds the payment
     * already there (unique auction_id) and does nothing.
     */
    public Optional<Payment> createForSoldAuction(AuctionEnded event) {
        if (repository.existsByAuctionId(event.auctionId())) {
            log.info("Payment for auction {} already exists: duplicate event ignored", event.auctionId());
            return Optional.empty();
        }
        Payment payment = new Payment(event.auctionId(), event.winnerId(), event.sellerId(), event.finalPrice(),
                properties.currency(), provider.name(), clock.instant());
        try {
            payment = repository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException e) {
            log.info("Payment for auction {} created concurrently: duplicate event ignored", event.auctionId());
            return Optional.empty();
        }

        // Register with the provider (Stripe: PaymentIntent). If it's down, the payment stays PENDING
        // without a reference and is registered when the winner pays.
        try {
            payment.setProviderRef(provider.register(payment));
            payment = repository.save(payment);
        } catch (ProviderUnavailableException e) {
            log.warn("Payment {} saved without provider reference: {}", payment.getId(), e.getMessage());
        }

        log.info("Payment {} PENDING: auction {}, payer {}, {} {}", payment.getId(), payment.getAuctionId(),
                payment.getPayerId(), payment.getAmount(), payment.getCurrency());
        events.publish(payment);
        return Optional.of(payment);
    }

    /**
     * The winner pays. simulateDecline uses a test card that is declined, to show the failure path.
     * A FAILED payment can be paid again; a COMPLETED one can't.
     */
    public Payment pay(Caller caller, String auctionId, boolean simulateDecline) {
        Payment payment = find(auctionId);
        if (!payment.getPayerId().equals(caller.userId())) {
            throw new ForbiddenException("Only the winner of auction " + auctionId + " can pay for it");
        }
        if (payment.getStatus() == PaymentStatus.COMPLETED) {
            throw new ConflictException("Auction " + auctionId + " is already paid");
        }

        ChargeResult result = provider.charge(payment, simulateDecline);
        payment.setProviderRef(result.providerRef());
        if (result.succeeded()) {
            payment.complete(clock.instant());
        } else {
            payment.fail(result.declineReason(), clock.instant());
        }
        try {
            payment = repository.save(payment);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw new ConflictException("Payment for auction " + auctionId + " was changed at the same time; try again");
        }

        log.info("Payment {} {} (auction {}){}", payment.getId(), payment.getStatus(), payment.getAuctionId(),
                result.succeeded() ? "" : ": " + result.declineReason());
        events.publish(payment);
        return payment;
    }

    /**
     * A Stripe webhook reported the final state of a PaymentIntent. Usually the payment was already
     * updated by pay(); then nothing changes and nothing is published again.
     */
    public void onProviderUpdate(String providerRef, boolean succeeded, String reason) {
        Optional<Payment> found = repository.findByProviderRef(providerRef);
        if (found.isEmpty()) {
            log.info("Webhook for unknown PaymentIntent {} ignored", providerRef);
            return;
        }
        Payment payment = found.get();
        PaymentStatus target = succeeded ? PaymentStatus.COMPLETED : PaymentStatus.FAILED;
        if (payment.getStatus() == target || payment.getStatus() == PaymentStatus.COMPLETED) {
            return;
        }
        if (succeeded) {
            payment.complete(clock.instant());
        } else {
            payment.fail(reason, clock.instant());
        }
        payment = repository.save(payment);
        log.info("Payment {} {} from Stripe webhook", payment.getId(), payment.getStatus());
        events.publish(payment);
    }

    /** Visible to the winner, the seller and admins; anyone else gets NOT_FOUND. */
    public Payment findForCaller(Caller caller, String auctionId) {
        Payment payment = find(auctionId);
        if (!caller.isAdmin() && !payment.involves(caller.userId())) {
            throw new NotFoundException("No payment for auction " + auctionId);
        }
        return payment;
    }

    /** Payments where the caller pays (won auctions) or gets paid (sold auctions), newest first. */
    public List<Payment> findMine(Caller caller) {
        return repository.findByPayerIdOrSellerIdOrderByCreatedAtDesc(caller.userId(), caller.userId());
    }

    private Payment find(String auctionId) {
        Long id;
        try {
            id = Long.valueOf(auctionId);
        } catch (NumberFormatException e) {
            throw new NotFoundException("No payment for auction " + auctionId);
        }
        return repository.findByAuctionId(id)
                .orElseThrow(() -> new NotFoundException("No payment for auction " + auctionId));
    }
}
