package com.auction.payment.provider;

import com.auction.payment.payment.Payment;

/**
 * Where the money actually moves. Picked at startup by PaymentProviderConfig:
 * Stripe (test mode) when STRIPE_SECRET_KEY is set, otherwise the simulated provider.
 */
public interface PaymentProvider {

    /** "STRIPE" or "SIMULATED", stored on each payment. */
    String name();

    /**
     * Registers the payment with the provider when the auction is sold (Stripe: creates the
     * PaymentIntent) and returns its reference. Throws ProviderUnavailableException if the
     * provider can't be reached; the payment then stays PENDING and is registered at pay time.
     */
    String register(Payment payment);

    /**
     * Charges the winner. There is no card form (the project has no frontend), so the charge uses a
     * test card: one that is accepted, or one that is declined when simulateDecline is true.
     */
    ChargeResult charge(Payment payment, boolean simulateDecline);
}
