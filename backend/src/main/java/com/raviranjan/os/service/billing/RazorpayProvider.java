package com.raviranjan.os.service.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Razorpay provider (Phase 6), plain java.net.http + Jackson.
 *
 * <p>Env: RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET, RAZORPAY_WEBHOOK_SECRET,
 * and RAZORPAY_PLAN_ID_PRO (a Razorpay Plan id for pro-monthly) for
 * subscriptions. Orders: POST /v1/orders (amount in paise, receipt =
 * idempotency key). Subscriptions: POST /v1/subscriptions.
 *
 * <p>Webhook verification: HMAC-SHA256(rawBody, webhookSecret) compared
 * constant-time with X-Razorpay-Signature. Grants happen only from
 * verified webhooks (payment.captured / order.paid /
 * subscription.activated|charged); the Checkout.js success callback is
 * never trusted. {@link #verifyCheckoutSignature} exists for UX
 * confirmation only.
 */
public class RazorpayProvider implements PaymentProvider {

    public static final String KEY = "razorpay";
    private static final String API_BASE = "https://api.razorpay.com/v1";

    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;
    private final String planIdPro;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public RazorpayProvider(String keyId, String keySecret, String webhookSecret,
                            String planIdPro, ObjectMapper objectMapper) {
        this.keyId = trim(keyId);
        this.keySecret = trim(keySecret);
        this.webhookSecret = trim(webhookSecret);
        this.planIdPro = trim(planIdPro);
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override public String providerKey() { return KEY; }

    @Override
    public boolean isConfigured() {
        return !Hmac.blank(keyId) && !Hmac.blank(keySecret) && !Hmac.blank(webhookSecret);
    }

    @Override public String publicKeyId() { return keyId; }

    @Override
    public CheckoutSession createOrder(CreateOrderRequest request) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("amount", request.amountMinor());
        body.put("currency", request.currency());
        body.put("receipt", truncate(request.idempotencyKey(), 40));
        body.put("payment_capture", 1);
        body.set("notes", notes(request));
        JsonNode response = post("/orders", body);
        String orderId = response.path("id").asText(null);
        if (Hmac.blank(orderId)) {
            throw new IllegalStateException("Razorpay order creation returned no id");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerOrderId", orderId);
        payload.put("keyId", keyId);
        return new CheckoutSession(orderId, null, payload);
    }

    @Override
    public CheckoutSession createSubscription(CreateOrderRequest request) {
        if (Hmac.blank(planIdPro)) {
            throw new IllegalStateException(
                    "RAZORPAY_PLAN_ID_PRO is not configured for subscriptions");
        }
        ObjectNode body = objectMapper.createObjectNode();
        body.put("plan_id", planIdPro);
        body.put("total_count", 120);
        body.put("customer_notify", 1);
        body.set("notes", notes(request));
        JsonNode response = post("/subscriptions", body);
        String subscriptionId = response.path("id").asText(null);
        if (Hmac.blank(subscriptionId)) {
            throw new IllegalStateException("Razorpay subscription creation returned no id");
        }
        // Checkout.js opens subscriptions with subscription_id; we surface
        // it as providerOrderId in the frontend contract.
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerOrderId", subscriptionId);
        payload.put("keyId", keyId);
        return new CheckoutSession(subscriptionId, subscriptionId, payload);
    }

    @Override
    public void cancelSubscription(String providerSubscriptionId) {
        if (Hmac.blank(providerSubscriptionId) || !isConfigured()) {
            return;
        }
        ObjectNode body = objectMapper.createObjectNode();
        body.put("cancel_at_cycle_end", 1);
        post("/subscriptions/" + providerSubscriptionId + "/cancel", body);
    }

    private ObjectNode notes(CreateOrderRequest request) {
        ObjectNode notes = objectMapper.createObjectNode();
        notes.put("user_id", request.userId().toString());
        notes.put("transaction_id", request.transactionId().toString());
        if (request.templateKey() != null) notes.put("template_key", request.templateKey());
        if (request.planKey() != null) notes.put("plan_key", request.planKey());
        return notes;
    }

    @Override
    public boolean verifyWebhookSignature(String rawBody, Map<String, String> headers) {
        if (Hmac.blank(webhookSecret) || rawBody == null) {
            return false;
        }
        String signature = Hmac.header(headers, "x-razorpay-signature");
        return Hmac.signaturesEqual(Hmac.hmacSha256Hex(webhookSecret, rawBody), signature);
    }

    /**
     * Checkout callback signature: HMAC-SHA256(order_id + "|" + payment_id,
     * keySecret). For UX confirmation only — entitlements still come from
     * the verified webhook.
     */
    public boolean verifyCheckoutSignature(String orderId, String paymentId, String signature) {
        if (Hmac.blank(keySecret) || orderId == null || paymentId == null) {
            return false;
        }
        return Hmac.signaturesEqual(
                Hmac.hmacSha256Hex(keySecret, orderId + "|" + paymentId), signature);
    }

    @Override
    public NormalizedWebhookEvent parseWebhook(String rawBody, Map<String, String> headers) {
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            String event = root.path("event").asText("");
            JsonNode payload = root.path("payload");
            JsonNode payment = payload.path("payment").path("entity");
            JsonNode order = payload.path("order").path("entity");
            JsonNode subscription = payload.path("subscription").path("entity");
            JsonNode refund = payload.path("refund").path("entity");

            // Razorpay sends x-razorpay-event-id; fall back to a stable
            // composite so replays still dedupe without it.
            String eventId = Hmac.header(headers, "x-razorpay-event-id");
            if (Hmac.blank(eventId)) {
                eventId = event + ":" + firstNonBlank(
                        text(payment, "id"), text(subscription, "id"),
                        text(order, "id"), text(refund, "id"));
            }

            WebhookEventType type = switch (event) {
                case "payment.captured", "order.paid" -> WebhookEventType.PAYMENT_SUCCEEDED;
                case "payment.failed" -> WebhookEventType.PAYMENT_FAILED;
                case "refund.created", "refund.processed" -> WebhookEventType.REFUND;
                case "subscription.activated" -> WebhookEventType.SUBSCRIPTION_ACTIVATED;
                case "subscription.charged" -> WebhookEventType.SUBSCRIPTION_RENEWED;
                case "subscription.cancelled" -> WebhookEventType.SUBSCRIPTION_CANCELLED;
                case "subscription.completed", "subscription.expired" ->
                        WebhookEventType.SUBSCRIPTION_EXPIRED;
                case "subscription.pending", "subscription.halted" ->
                        WebhookEventType.PAYMENT_FAILED_SUBSCRIPTION;
                default -> WebhookEventType.IGNORED;
            };
            if (type == WebhookEventType.IGNORED) {
                return NormalizedWebhookEvent.ignored(eventId, "razorpay:" + event);
            }

            JsonNode notes = !order.path("notes").isMissingNode()
                    ? order.path("notes") : subscription.path("notes");
            Long amount = longOrNull(payment, "amount");
            if (amount == null) amount = longOrNull(order, "amount");
            if (amount == null) amount = longOrNull(refund, "amount");
            String currency = firstNonBlank(text(payment, "currency"), text(order, "currency"));

            return new NormalizedWebhookEvent(
                    eventId, type,
                    firstNonBlank(text(payment, "order_id"), text(order, "id")),
                    firstNonBlank(text(payment, "id"), text(refund, "payment_id")),
                    text(subscription, "id"),
                    amount, currency,
                    epochSeconds(subscription, "current_start"),
                    epochSeconds(subscription, "current_end"),
                    uuid(text(notes, "user_id")),
                    text(notes, "plan_key"),
                    text(notes, "template_key"),
                    "razorpay:" + event);
        } catch (Exception e) {
            throw new IllegalArgumentException("Unparseable Razorpay webhook body", e);
        }
    }

    private JsonNode post(String path, ObjectNode body) {
        try {
            String auth = Base64.getEncoder().encodeToString(
                    (keyId + ":" + keySecret).getBytes(StandardCharsets.UTF_8));
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(API_BASE + path))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Basic " + auth)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException(
                        "Razorpay API error (HTTP " + response.statusCode() + ")");
            }
            return objectMapper.readTree(response.body());
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Razorpay API call failed", e);
        }
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String text(JsonNode node, String field) {
        return node != null && node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private static Long longOrNull(JsonNode node, String field) {
        return node != null && node.hasNonNull(field) ? node.get(field).asLong() : null;
    }

    private static Instant epochSeconds(JsonNode node, String field) {
        Long value = longOrNull(node, field);
        return value == null || value == 0 ? null : Instant.ofEpochSecond(value);
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (!Hmac.blank(value)) return value;
        }
        return null;
    }

    private static UUID uuid(String value) {
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
