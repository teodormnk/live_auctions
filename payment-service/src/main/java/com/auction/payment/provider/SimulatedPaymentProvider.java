package com.auction.payment.provider;

import java.util.UUID;

import com.auction.payment.payment.Payment;

/**
 * Used when no Stripe key is configured, so the project runs for everyone without a Stripe account.
 * Behaves like Stripe's test cards: the charge succeeds, or is declined when asked to.
 */
public class SimulatedPaymentProvider implements PaymentProvider {

    public static final String NAME = "SIMULATED";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String register(Payment payment) {
        return "sim_" + UUID.randomUUID();
    }

    @Override
    public ChargeResult charge(Payment payment, boolean simulateDecline) {
        String ref = payment.getProviderRef() != null ? payment.getProviderRef() : register(payment);
        return simulateDecline
                ? ChargeResult.declined(ref, "Your card was declined. (simulated)")
                : ChargeResult.succeeded(ref);
    }
}
