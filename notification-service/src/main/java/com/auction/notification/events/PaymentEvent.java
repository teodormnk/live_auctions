package com.auction.notification.events;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Topics payment.pending, payment.completed and payment.failed, published by payment-service.
 * failureReason is set only on payment.failed.
 */
public record PaymentEvent(Long auctionId, UUID paymentId, Long payerId, Long sellerId, BigDecimal amount,
                           String currency, String status, String provider, String failureReason,
                           Instant timestamp) {
}
