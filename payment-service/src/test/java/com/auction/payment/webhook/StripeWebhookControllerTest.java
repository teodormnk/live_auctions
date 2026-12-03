package com.auction.payment.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.auction.payment.AbstractIntegrationTest;
import com.auction.payment.payment.Payment;
import com.auction.payment.payment.PaymentStatus;
import com.stripe.Stripe;

/** The webhook trusts only requests signed with the webhook secret, the way Stripe signs them. */
class StripeWebhookControllerTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Test
    void signedSucceededEventCompletesThePayment() throws Exception {
        Payment payment = new Payment(200L, 42L, 7L, new BigDecimal("50.00"), "ron", "STRIPE", Instant.now());
        payment.setProviderRef("pi_test_200");
        repository.save(payment);

        String payload = event("payment_intent.succeeded", "pi_test_200");
        mockMvc.perform(post(StripeWebhookController.PATH).contentType(MediaType.APPLICATION_JSON)
                        .header("Stripe-Signature", sign(payload)).content(payload))
                .andExpect(status().isOk());

        assertThat(repository.findByAuctionId(200L).orElseThrow().getStatus()).isEqualTo(PaymentStatus.COMPLETED);
    }

    @Test
    void badSignatureIsRejected() throws Exception {
        String payload = event("payment_intent.succeeded", "pi_test_201");
        mockMvc.perform(post(StripeWebhookController.PATH).contentType(MediaType.APPLICATION_JSON)
                        .header("Stripe-Signature", "t=1,v1=00").content(payload))
                .andExpect(status().isBadRequest());
    }

    private static String event(String type, String intentId) {
        return """
                {"id":"evt_test","object":"event","api_version":"%s","type":"%s",
                 "data":{"object":{"id":"%s","object":"payment_intent","status":"succeeded"}}}"""
                .formatted(Stripe.API_VERSION, type, intentId);
    }

    /** Stripe-Signature: t=<unix time>,v1=<hex HMAC-SHA256 of "t.payload" with the webhook secret> */
    private static String sign(String payload) throws Exception {
        long t = Instant.now().getEpochSecond();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] hmac = mac.doFinal((t + "." + payload).getBytes(StandardCharsets.UTF_8));
        return "t=" + t + ",v1=" + HexFormat.of().formatHex(hmac);
    }
}
