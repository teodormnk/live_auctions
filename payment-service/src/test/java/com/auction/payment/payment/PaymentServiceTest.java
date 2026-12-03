package com.auction.payment.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import com.auction.payment.common.Caller;
import com.auction.payment.common.ConflictException;
import com.auction.payment.common.ForbiddenException;
import com.auction.payment.common.NotFoundException;
import com.auction.payment.common.Role;
import com.auction.payment.events.AuctionEnded;
import com.auction.payment.events.PaymentEventPublisher;
import com.auction.payment.provider.PaymentProperties;
import com.auction.payment.provider.SimulatedPaymentProvider;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final AuctionEnded SOLD = new AuctionEnded(12L, 7L, "Ceas", "SOLD", 42L,
            new BigDecimal("180.00"), NOW);
    private static final Caller WINNER = new Caller(42L, Role.BUYER);

    @Mock
    PaymentRepository repository;

    @Mock
    PaymentEventPublisher events;

    PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService(repository, new SimulatedPaymentProvider(), events,
                new PaymentProperties("simulated", "ron", "", ""), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void soldAuctionCreatesAPendingPaymentForTheWinner() {
        when(repository.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        Payment payment = service.createForSoldAuction(SOLD).orElseThrow();

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.PENDING);
        assertThat(payment.getPayerId()).isEqualTo(42L);
        assertThat(payment.getSellerId()).isEqualTo(7L);
        assertThat(payment.getAmount()).isEqualByComparingTo("180.00");
        assertThat(payment.getCurrency()).isEqualTo("ron");
        assertThat(payment.getProvider()).isEqualTo("SIMULATED");
        assertThat(payment.getProviderRef()).startsWith("sim_");
        verify(events).publish(payment);
    }

    @Test
    void duplicateAuctionEndedIsIgnored() {
        when(repository.existsByAuctionId(12L)).thenReturn(true);

        assertThat(service.createForSoldAuction(SOLD)).isEmpty();

        verify(repository, never()).saveAndFlush(any());
        verify(events, never()).publish(any());
    }

    @Test
    void duplicateCreatedConcurrentlyIsIgnored() {
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("unique"));

        assertThat(service.createForSoldAuction(SOLD)).isEmpty();
        verify(events, never()).publish(any());
    }

    @Test
    void winnerPaysAndThePaymentIsCompleted() {
        when(repository.findByAuctionId(12L)).thenReturn(Optional.of(pending()));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        Payment payment = service.pay(WINNER, "12", false);

        assertThat(payment.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        verify(events).publish(payment);
    }

    @Test
    void declinedCardFailsThePaymentAndTheWinnerCanRetry() {
        Payment pending = pending();
        when(repository.findByAuctionId(12L)).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        Payment failed = service.pay(WINNER, "12", true);
        assertThat(failed.getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(failed.getFailureReason()).contains("declined");

        Payment retried = service.pay(WINNER, "12", false);
        assertThat(retried.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        assertThat(retried.getFailureReason()).isNull();
    }

    @Test
    void onlyTheWinnerCanPay() {
        when(repository.findByAuctionId(12L)).thenReturn(Optional.of(pending()));

        assertThatThrownBy(() -> service.pay(new Caller(7L, Role.SELLER), "12", false))
                .isInstanceOf(ForbiddenException.class);
        verify(events, never()).publish(any());
    }

    @Test
    void aCompletedPaymentCannotBePaidAgain() {
        Payment paid = pending();
        paid.complete(NOW);
        when(repository.findByAuctionId(12L)).thenReturn(Optional.of(paid));

        assertThatThrownBy(() -> service.pay(WINNER, "12", false)).isInstanceOf(ConflictException.class);
    }

    @Test
    void strangersDoNotSeeThePayment() {
        when(repository.findByAuctionId(12L)).thenReturn(Optional.of(pending()));

        assertThatThrownBy(() -> service.findForCaller(new Caller(99L, Role.BUYER), "12"))
                .isInstanceOf(NotFoundException.class);
        assertThat(service.findForCaller(new Caller(99L, Role.ADMIN), "12").getAuctionId()).isEqualTo(12L);
        assertThat(service.findForCaller(new Caller(7L, Role.SELLER), "12").getAuctionId()).isEqualTo(12L);
    }

    @Test
    void unknownOrInvalidAuctionIsNotFound() {
        assertThatThrownBy(() -> service.pay(WINNER, "abc", false)).isInstanceOf(NotFoundException.class);
        when(repository.findByAuctionId(5L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.pay(WINNER, "5", false)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void webhookCompletesAPendingPaymentOnce() {
        Payment pending = pending();
        pending.setProviderRef("pi_123");
        when(repository.findByProviderRef("pi_123")).thenReturn(Optional.of(pending));
        when(repository.save(any())).thenAnswer(i -> i.getArgument(0));

        service.onProviderUpdate("pi_123", true, null);
        service.onProviderUpdate("pi_123", true, null);

        assertThat(pending.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
        verify(events).publish(pending);   // only once
    }

    private static Payment pending() {
        Payment payment = new Payment(12L, 42L, 7L, new BigDecimal("180.00"), "ron", "SIMULATED", NOW);
        payment.setProviderRef("sim_1");
        return payment;
    }
}
