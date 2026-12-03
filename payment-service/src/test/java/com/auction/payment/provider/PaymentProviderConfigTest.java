package com.auction.payment.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

/** Which provider is used, and the Stripe amount conversion. No call goes to Stripe. */
class PaymentProviderConfigTest {

    private final PaymentProviderConfig config = new PaymentProviderConfig();

    @Test
    void autoWithoutKeyIsSimulated() {
        assertThat(config.paymentProvider(new PaymentProperties("auto", "ron", "", "")))
                .isInstanceOf(SimulatedPaymentProvider.class);
    }

    @Test
    void autoWithTestKeyIsStripe() {
        assertThat(config.paymentProvider(new PaymentProperties("auto", "ron", "sk_test_abc", "")))
                .isInstanceOf(StripePaymentProvider.class);
    }

    @Test
    void simulatedWinsOverAKey() {
        assertThat(config.paymentProvider(new PaymentProperties("simulated", "ron", "sk_test_abc", "")))
                .isInstanceOf(SimulatedPaymentProvider.class);
    }

    @Test
    void refusesALiveKey() {
        assertThatThrownBy(() -> config.paymentProvider(new PaymentProperties("auto", "ron", "sk_live_abc", "")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("test-mode");
    }

    @Test
    void stripeWithoutKeyFailsAtStartup() {
        assertThatThrownBy(() -> config.paymentProvider(new PaymentProperties("stripe", "ron", "", "")))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void stripeAmountsAreInMinorUnits() {
        assertThat(StripePaymentProvider.toMinorUnits(new BigDecimal("180.50"))).isEqualTo(18050L);
        assertThat(StripePaymentProvider.toMinorUnits(new BigDecimal("30"))).isEqualTo(3000L);
    }
}
