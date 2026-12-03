package com.auction.payment.payment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByAuctionId(Long auctionId);

    Optional<Payment> findByProviderRef(String providerRef);

    boolean existsByAuctionId(Long auctionId);

    List<Payment> findByPayerIdOrSellerIdOrderByCreatedAtDesc(Long payerId, Long sellerId);
}
