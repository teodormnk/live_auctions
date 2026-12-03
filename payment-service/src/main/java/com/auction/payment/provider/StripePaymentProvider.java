package com.auction.payment.provider;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.auction.payment.payment.Payment;
import com.stripe.StripeClient;
import com.stripe.exception.CardException;
import com.stripe.exception.StripeException;
import com.stripe.model.PaymentIntent;
import com.stripe.net.RequestOptions;
import com.stripe.param.PaymentIntentConfirmParams;
import com.stripe.param.PaymentIntentCreateParams;

import lombok.extern.slf4j.Slf4j;

/**
 * Stripe in test mode (no real money). When the auction is sold a PaymentIntent is created;
 * paying confirms it with one of Stripe's test payment methods, since there is no card form:
 * pm_card_visa is accepted, pm_card_chargeDeclined is declined.
 * See https://docs.stripe.com/testing
 */
@Slf4j
public class StripePaymentProvider implements PaymentProvider {

    public static final String NAME = "STRIPE";
    static final String TEST_CARD_OK = "pm_card_visa";
    static final String TEST_CARD_DECLINED = "pm_card_chargeDeclined";

    private final StripeClient stripe;

    public StripePaymentProvider(StripeClient stripe) {
        this.stripe = stripe;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String register(Payment payment) {
        PaymentIntentCreateParams params = PaymentIntentCreateParams.builder()
                .setAmount(toMinorUnits(payment.getAmount()))
                .setCurrency(payment.getCurrency())
                .setDescription("Auction #" + payment.getAuctionId())
                .putMetadata("auctionId", String.valueOf(payment.getAuctionId()))
                .putMetadata("paymentId", payment.getId().toString())
                // Card only, no redirects: the intent can be confirmed from the server
                .setAutomaticPaymentMethods(PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                        .setEnabled(true)
                        .setAllowRedirects(PaymentIntentCreateParams.AutomaticPaymentMethods.AllowRedirects.NEVER)
                        .build())
                .build();
        // Same key for the same auction: Stripe returns the same PaymentIntent on a retry
        RequestOptions options = RequestOptions.builder()
                .setIdempotencyKey("auction-" + payment.getAuctionId() + "-" + payment.getId())
                .build();
        try {
            PaymentIntent intent = stripe.v1().paymentIntents().create(params, options);
            log.info("Created Stripe PaymentIntent {} for auction {}", intent.getId(), payment.getAuctionId());
            return intent.getId();
        } catch (StripeException e) {
            throw new ProviderUnavailableException("Stripe could not create the payment: " + e.getMessage(), e);
        }
    }

    @Override
    public ChargeResult charge(Payment payment, boolean simulateDecline) {
        String intentId = payment.getProviderRef() != null ? payment.getProviderRef() : register(payment);
        PaymentIntentConfirmParams params = PaymentIntentConfirmParams.builder()
                .setPaymentMethod(simulateDecline ? TEST_CARD_DECLINED : TEST_CARD_OK)
                .build();
        try {
            PaymentIntent intent = stripe.v1().paymentIntents().confirm(intentId, params);
            if ("succeeded".equals(intent.getStatus())) {
                return ChargeResult.succeeded(intentId);
            }
            String reason = intent.getLastPaymentError() != null
                    ? intent.getLastPaymentError().getMessage()
                    : "Stripe status " + intent.getStatus();
            return ChargeResult.declined(intentId, reason);
        } catch (CardException e) {
            // A declined card is a normal outcome, not an error
            return ChargeResult.declined(intentId, e.getUserMessage() != null ? e.getUserMessage() : e.getMessage());
        } catch (StripeException e) {
            throw new ProviderUnavailableException("Stripe could not confirm the payment: " + e.getMessage(), e);
        }
    }

    /** 180.50 RON -> 18050 bani: Stripe takes amounts in the currency's smallest unit. */
    static long toMinorUnits(BigDecimal amount) {
        return amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }
}
