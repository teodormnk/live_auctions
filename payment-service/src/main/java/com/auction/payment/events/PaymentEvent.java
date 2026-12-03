package com.auction.payment.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.auction.payment.payment.Payment;

/**
 * Published on payment.pending, payment.completed and payment.failed (same fields on all three).
 * failureReason is set only on payment.failed.
 */
public record PaymentEvent(Long auctionId, UUID paymentId, Long payerId, Long sellerId, BigDecimal amount,
                           String currency, String status, String provider, String failureReason,
                           Instant timestamp) {

    public static PaymentEvent of(Payment p) {
        return new PaymentEvent(p.getAuctionId(), p.getId(), p.getPayerId(), p.getSellerId(), p.getAmount(),
                p.getCurrency(), p.getStatus().name(), p.getProvider(), p.getFailureReason(), p.getUpdatedAt());
    }
}
