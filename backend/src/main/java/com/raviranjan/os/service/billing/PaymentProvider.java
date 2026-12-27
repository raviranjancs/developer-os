package com.raviranjan.os.service.billing;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Payment provider abstraction (Phase 6): sandbox (dev/test only),
 * Razorpay and Stripe. Implementations use java.net.http + Jackson —
 * no provider SDK dependency.
 *
 * <p>Entitlements are granted ONLY from {@link #parseWebhook} events
 * whose signature {@link #verifyWebhookSignature} accepted. A checkout
 * redirect/callback from the frontend never grants anything.
 */
public interface PaymentProvider {

    String providerKey();

    /** True when the credentials needed to charge + verify webhooks exist. */
    boolean isConfigured();

    /** True only for the dev/test sandbox provider. */
    default boolean isSandbox() { return false; }

    /** Public key id safe to send to the browser (Razorpay), else null. */
    default String publicKeyId() { return null; }

    CheckoutSession createOrder(CreateOrderRequest request);

    CheckoutSession createSubscription(CreateOrderRequest request);

    /** Ask the provider to cancel at period end. Default: local-only. */
    default void cancelSubscription(String providerSubscriptionId) {}

    boolean verifyWebhookSignature(String rawBody, Map<String, String> headers);

    NormalizedWebhookEvent parseWebhook(String rawBody, Map<String, String> headers);

    record CreateOrderRequest(
            UUID transactionId,
            UUID userId,
            String userEmail,
            long amountMinor,
            String currency,
            String purpose,
            String templateKey,
            String planKey,
            String idempotencyKey,
            String description
    ) {}

    /**
     * @param providerOrderId order/session id; for Razorpay subscriptions
     *                        this is the subscription id (what Checkout.js needs)
     * @param checkoutPayload provider fields safe for the frontend
     *                        (never secrets)
     */
    record CheckoutSession(
            String providerOrderId,
            String providerSubscriptionId,
            Map<String, Object> checkoutPayload
    ) {}

    enum WebhookEventType {
        PAYMENT_SUCCEEDED,
        PAYMENT_FAILED,
        REFUND,
        SUBSCRIPTION_ACTIVATED,
        SUBSCRIPTION_RENEWED,
        SUBSCRIPTION_CANCELLED,
        SUBSCRIPTION_EXPIRED,
        PAYMENT_FAILED_SUBSCRIPTION,
        IGNORED
    }

    /**
     * Provider-neutral webhook. {@code userId}/{@code planKey}/
     * {@code templateKey} come from provider metadata/notes we set at
     * checkout creation (server-side), never from the client.
     */
    record NormalizedWebhookEvent(
            String eventId,
            WebhookEventType type,
            String providerOrderId,
            String providerPaymentId,
            String providerSubscriptionId,
            Long amountMinor,
            String currency,
            Instant periodStart,
            Instant periodEnd,
            UUID userId,
            String planKey,
            String templateKey,
            String rawRef
    ) {
        public static NormalizedWebhookEvent ignored(String eventId, String rawRef) {
            return new NormalizedWebhookEvent(eventId, WebhookEventType.IGNORED,
                    null, null, null, null, null, null, null, null, null, null, rawRef);
        }
    }
}
