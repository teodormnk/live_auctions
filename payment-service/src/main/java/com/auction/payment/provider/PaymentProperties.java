package com.auction.payment.provider;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * payment.* in application.yml.
 *
 * @param provider       auto (Stripe if a secret key is set, otherwise simulated), stripe or simulated
 * @param currency       ISO code sent to Stripe, lower case (e.g. ron)
 * @param stripeSecretKey test-mode secret key (sk_test_...), from STRIPE_SECRET_KEY; empty = no Stripe
 * @param stripeWebhookSecret signing secret of the webhook endpoint (whsec_...); empty = webhook disabled
 */
@ConfigurationProperties(prefix = "payment")
public record PaymentProperties(String provider, String currency, String stripeSecretKey,
                                String stripeWebhookSecret) {

    public boolean hasStripeKey() {
        return stripeSecretKey != null && !stripeSecretKey.isBlank();
    }

    public boolean hasWebhookSecret() {
        return stripeWebhookSecret != null && !stripeWebhookSecret.isBlank();
    }
}
