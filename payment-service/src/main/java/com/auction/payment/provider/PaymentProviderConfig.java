package com.auction.payment.provider;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.stripe.StripeClient;

import lombok.extern.slf4j.Slf4j;

/** Chooses the payment provider once, at startup, from payment.provider and the Stripe key. */
@Slf4j
@Configuration
public class PaymentProviderConfig {

    @Bean
    public PaymentProvider paymentProvider(PaymentProperties properties) {
        String mode = properties.provider() == null ? "auto" : properties.provider().toLowerCase();
        boolean useStripe = switch (mode) {
            case "stripe" -> true;
            case "simulated" -> false;
            case "auto" -> properties.hasStripeKey();
            default -> throw new IllegalStateException("payment.provider must be auto, stripe or simulated, not " + mode);
        };

        if (!useStripe) {
            log.info("Payment provider: SIMULATED (set STRIPE_SECRET_KEY to use Stripe test mode)");
            return new SimulatedPaymentProvider();
        }
        if (!properties.hasStripeKey()) {
            throw new IllegalStateException("payment.provider=stripe needs STRIPE_SECRET_KEY");
        }
        // This is a student project: never move real money
        if (!properties.stripeSecretKey().startsWith("sk_test_") && !properties.stripeSecretKey().startsWith("rk_test_")) {
            throw new IllegalStateException("STRIPE_SECRET_KEY must be a test-mode key (sk_test_...)");
        }
        log.info("Payment provider: STRIPE (test mode)");
        return new StripePaymentProvider(new StripeClient(properties.stripeSecretKey()));
    }
}
