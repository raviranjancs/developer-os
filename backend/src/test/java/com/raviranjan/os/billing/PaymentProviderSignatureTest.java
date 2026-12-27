package com.raviranjan.os.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.service.billing.PaymentProvider.NormalizedWebhookEvent;
import com.raviranjan.os.service.billing.PaymentProvider.WebhookEventType;
import com.raviranjan.os.service.billing.RazorpayProvider;
import com.raviranjan.os.service.billing.SandboxProvider;
import com.raviranjan.os.service.billing.StripeProvider;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 6 provider signature verification + webhook parsing:
 * sandbox HMAC, Razorpay HMAC (webhook + checkout), Stripe
 * t=/v1= HMAC with timestamp tolerance, and the sandbox prod guard.
 */
class PaymentProviderSignatureTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    static String hmac(String secret, String data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    }

    // ---------------------------------------------------------------
    // Sandbox
    // ---------------------------------------------------------------

    @Test
    void sandboxSignatureValidAndInvalid() throws Exception {
        SandboxProvider sandbox = new SandboxProvider(true, "test-secret", objectMapper);
        String body = "{\"eventId\":\"evt_1\",\"type\":\"PAYMENT_SUCCEEDED\"}";
        assertTrue(sandbox.verifyWebhookSignature(body,
                Map.of("x-sandbox-signature", hmac("test-secret", body))));
        assertFalse(sandbox.verifyWebhookSignature(body,
                Map.of("x-sandbox-signature", hmac("wrong-secret", body))));
        assertFalse(sandbox.verifyWebhookSignature(body, Map.of()));
        assertFalse(sandbox.verifyWebhookSignature(body + "tampered",
                Map.of("x-sandbox-signature", hmac("test-secret", body))));
    }

    @Test
    void sandboxRefusedInProdProfile() {
        assertFalse(SandboxProvider.isAllowed(List.of("prod"), true),
                "prod profile always refuses sandbox, even with the flag");
        assertFalse(SandboxProvider.isAllowed(List.of("prod", "dev"), true));
        assertTrue(SandboxProvider.isAllowed(List.of("dev"), false));
        assertTrue(SandboxProvider.isAllowed(List.of("test"), false));
        assertTrue(SandboxProvider.isAllowed(List.of(), true));
        assertFalse(SandboxProvider.isAllowed(List.of(), false));
        assertFalse(SandboxProvider.isAllowed(List.of("staging"), false));

        SandboxProvider disabled = new SandboxProvider(false, null, objectMapper);
        assertFalse(disabled.isConfigured());
        assertFalse(disabled.verifyWebhookSignature("{}", Map.of(
                "x-sandbox-signature", "anything")));
    }

    // ---------------------------------------------------------------
    // Razorpay
    // ---------------------------------------------------------------

    @Test
    void razorpayWebhookSignatureAndParse() throws Exception {
        RazorpayProvider razorpay = new RazorpayProvider(
                "rzp_test_key", "key-secret", "webhook-secret", "plan_123", objectMapper);
        UUID userId = UUID.randomUUID();
        String body = """
                {"event":"payment.captured","payload":{"payment":{"entity":{
                  "id":"pay_123","order_id":"order_123","amount":49900,
                  "currency":"INR","status":"captured"}},
                 "order":{"entity":{"id":"order_123","amount":49900,"currency":"INR",
                  "notes":{"user_id":"%s","template_key":"editorial"}}}}}
                """.formatted(userId);
        assertTrue(razorpay.verifyWebhookSignature(body,
                Map.of("x-razorpay-signature", hmac("webhook-secret", body))));
        assertFalse(razorpay.verifyWebhookSignature(body,
                Map.of("x-razorpay-signature", hmac("key-secret", body))));
        assertFalse(razorpay.verifyWebhookSignature(body, Map.of()));

        NormalizedWebhookEvent event = razorpay.parseWebhook(body,
                Map.of("x-razorpay-event-id", "evt_rzp_1"));
        assertEquals("evt_rzp_1", event.eventId());
        assertEquals(WebhookEventType.PAYMENT_SUCCEEDED, event.type());
        assertEquals("order_123", event.providerOrderId());
        assertEquals("pay_123", event.providerPaymentId());
        assertEquals(49900L, event.amountMinor());
        assertEquals(userId, event.userId());
        assertEquals("editorial", event.templateKey());
    }

    @Test
    void razorpaySubscriptionParseAndCheckoutSignature() throws Exception {
        RazorpayProvider razorpay = new RazorpayProvider(
                "rzp_test_key", "key-secret", "webhook-secret", "plan_123", objectMapper);
        String body = """
                {"event":"subscription.charged","payload":{
                 "subscription":{"entity":{"id":"sub_123","current_start":1700000000,
                   "current_end":1702592000,"notes":{"plan_key":"pro-monthly"}}},
                 "payment":{"entity":{"id":"pay_9","amount":19900,"currency":"INR"}}}}
                """;
        NormalizedWebhookEvent event = razorpay.parseWebhook(body, Map.of());
        assertEquals(WebhookEventType.SUBSCRIPTION_RENEWED, event.type());
        assertEquals("sub_123", event.providerSubscriptionId());
        assertEquals(Instant.ofEpochSecond(1702592000), event.periodEnd());
        assertEquals("pro-monthly", event.planKey());
        assertTrue(event.eventId().contains("pay_9"),
                "fallback event id dedupes replays without the header");

        String signature = hmac("key-secret", "order_123|pay_123");
        assertTrue(razorpay.verifyCheckoutSignature("order_123", "pay_123", signature));
        assertFalse(razorpay.verifyCheckoutSignature("order_123", "pay_999", signature));
    }

    // ---------------------------------------------------------------
    // Stripe
    // ---------------------------------------------------------------

    @Test
    void stripeWebhookSignatureToleranceAndParse() throws Exception {
        StripeProvider stripe = new StripeProvider(
                "sk_test_x", "whsec_test", "price_123",
                "http://localhost:3000", objectMapper);
        UUID userId = UUID.randomUUID();
        String body = """
                {"id":"evt_stripe_1","type":"checkout.session.completed",
                 "data":{"object":{"id":"cs_123","mode":"payment",
                   "amount_total":49900,"currency":"inr","payment_intent":"pi_123",
                   "metadata":{"user_id":"%s","template_key":"editorial"}}}}
                """.formatted(userId);
        long now = Instant.now().getEpochSecond();
        String header = "t=" + now + ",v1=" + hmac("whsec_test", now + "." + body);
        assertTrue(stripe.verifyWebhookSignature(body, Map.of("stripe-signature", header)));
        assertFalse(stripe.verifyWebhookSignature(body,
                Map.of("stripe-signature", "t=" + now + ",v1=" + hmac("whsec_wrong", now + "." + body))));
        assertFalse(stripe.verifyWebhookSignature(body, Map.of()));

        long stale = now - 3600;
        String staleHeader = "t=" + stale + ",v1=" + hmac("whsec_test", stale + "." + body);
        assertFalse(stripe.verifyWebhookSignature(body,
                Map.of("stripe-signature", staleHeader)),
                "timestamps outside the 5-minute tolerance are rejected");

        NormalizedWebhookEvent event = stripe.parseWebhook(body, Map.of());
        assertEquals("evt_stripe_1", event.eventId());
        assertEquals(WebhookEventType.PAYMENT_SUCCEEDED, event.type());
        assertEquals("cs_123", event.providerOrderId());
        assertEquals("pi_123", event.providerPaymentId());
        assertEquals(49900L, event.amountMinor());
        assertEquals("INR", event.currency());
        assertEquals(userId, event.userId());
    }

    @Test
    void stripeInvoiceAndRefundParse() {
        StripeProvider stripe = new StripeProvider(
                "sk_test_x", "whsec_test", "price_123",
                "http://localhost:3000", objectMapper);
        String invoice = """
                {"id":"evt_2","type":"invoice.paid","data":{"object":{
                  "id":"in_1","amount_paid":19900,"currency":"inr",
                  "payment_intent":"pi_2","subscription":"sub_stripe_1",
                  "lines":{"data":[{"period":{"start":1700000000,"end":1702592000}}]}}}}
                """;
        NormalizedWebhookEvent renewed = stripe.parseWebhook(invoice, Map.of());
        assertEquals(WebhookEventType.SUBSCRIPTION_RENEWED, renewed.type());
        assertEquals("sub_stripe_1", renewed.providerSubscriptionId());
        assertEquals(Instant.ofEpochSecond(1702592000), renewed.periodEnd());

        String refund = """
                {"id":"evt_3","type":"charge.refunded","data":{"object":{
                  "id":"ch_1","payment_intent":"pi_123","amount_refunded":49900,
                  "currency":"inr"}}}
                """;
        NormalizedWebhookEvent refunded = stripe.parseWebhook(refund, Map.of());
        assertEquals(WebhookEventType.REFUND, refunded.type());
        assertEquals("pi_123", refunded.providerPaymentId());

        String unknown = """
                {"id":"evt_4","type":"customer.created","data":{"object":{"id":"cus_1"}}}
                """;
        assertEquals(WebhookEventType.IGNORED,
                stripe.parseWebhook(unknown, Map.of()).type());
    }
}
