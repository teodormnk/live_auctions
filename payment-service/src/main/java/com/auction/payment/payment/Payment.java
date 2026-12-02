package com.auction.payment.payment;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The winner's payment for one auction. The schema is owned by Flyway (V1__create_payments.sql). */
@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment {

    @Id
    private UUID id;

    @Column(name = "auction_id", nullable = false, unique = true)
    private Long auctionId;

    @Column(name = "payer_id", nullable = false)
    private Long payerId;

    @Column(name = "seller_id", nullable = false)
    private Long sellerId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status;

    @Column(nullable = false)
    private String provider;

    @Column(name = "provider_ref", unique = true)
    private String providerRef;

    @Column(name = "failure_reason")
    private String failureReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Optimistic locking: two concurrent "pay" calls can't both update the same row
    @Version
    private Long version;

    public Payment(Long auctionId, Long payerId, Long sellerId, BigDecimal amount, String currency, String provider,
                   Instant now) {
        this.id = UUID.randomUUID();
        this.auctionId = auctionId;
        this.payerId = payerId;
        this.sellerId = sellerId;
        this.amount = amount;
        this.currency = currency;
        this.provider = provider;
        this.status = PaymentStatus.PENDING;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void complete(Instant now) {
        this.status = PaymentStatus.COMPLETED;
        this.failureReason = null;
        this.updatedAt = now;
    }

    public void fail(String reason, Instant now) {
        this.status = PaymentStatus.FAILED;
        this.failureReason = reason;
        this.updatedAt = now;
    }

    public boolean involves(Long userId) {
        return payerId.equals(userId) || sellerId.equals(userId);
    }
}
