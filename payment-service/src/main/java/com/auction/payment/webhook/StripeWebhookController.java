package com.auction.payment.webhook;

import java.util.Optional;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.auction.payment.payment.PaymentService;
import com.auction.payment.provider.PaymentProperties;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.StripeObject;
import com.stripe.net.Webhook;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Stripe calls this when a PaymentIntent succeeds or fails (README flow 4.2). It is the only REST
 * endpoint of the service, because Stripe sends plain JSON, not GraphQL. Requests are trusted only
 * with a valid Stripe-Signature (STRIPE_WEBHOOK_SECRET); the Gateway lets them through without a JWT.
 * Locally: stripe listen --forward-to localhost:8080/api/payments/stripe/webhook
 */
@Slf4j
@RestController
@RequiredArgsConstructor
public class StripeWebhookController {

    public static final String PATH = "/api/payments/stripe/webhook";

    private final PaymentService payments;
    private final PaymentProperties properties;

    @PostMapping(PATH)
    public ResponseEntity<Void> handle(@RequestBody String payload,
                                       @RequestHeader(name = "Stripe-Signature", required = false) String signature) {
        if (!properties.hasWebhookSecret()) {
            return ResponseEntity.notFound().build();
        }
        Event event;
        try {
            event = Webhook.constructEvent(payload, signature, properties.stripeWebhookSecret());
        } catch (SignatureVerificationException | RuntimeException e) {
            log.warn("Rejected Stripe webhook: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        }

        switch (event.getType()) {
            case "payment_intent.succeeded" -> intent(event).ifPresent(pi -> payments.onProviderUpdate(pi.getId(), true, null));
            case "payment_intent.payment_failed" -> intent(event).ifPresent(pi -> payments.onProviderUpdate(pi.getId(),
                    false, pi.getLastPaymentError() != null ? pi.getLastPaymentError().getMessage() : "Payment failed"));
            default -> log.debug("Stripe webhook {} ignored", event.getType());
        }
        // 200 for every verified event, otherwise Stripe keeps retrying it
        return ResponseEntity.ok().build();
    }

    private static Optional<PaymentIntent> intent(Event event) {
        Optional<StripeObject> object = event.getDataObjectDeserializer().getObject();
        if (object.isEmpty()) {
            log.warn("Stripe webhook {} uses another API version; could not read it", event.getId());
        }
        return object.filter(PaymentIntent.class::isInstance).map(PaymentIntent.class::cast);
    }
}
