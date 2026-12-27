package com.raviranjan.os.service.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Stripe provider (Phase 6), plain java.net.http + Jackson, form-encoded
 * API calls as Stripe requires.
 *
 * <p>Env: STRIPE_SECRET_KEY, STRIPE_WEBHOOK_SECRET, STRIPE_PRICE_ID_PRO
 * (recurring Price id for pro-monthly). Checkout: POST
 * /v1/checkout/sessions (mode=payment with price_data for one-time,
 * mode=subscription with the price id). The frontend redirects to
 * {@code checkoutUrl}; the redirect grants nothing — entitlements come
 * only from verified webhooks.
 *
 * <p>Webhook verification: Stripe-Signature {@code t=...,v1=...},
 * HMAC-SHA256(t + "." + rawBody, webhookSecret), 5-minute tolerance.
 */
public class StripeProvider implements PaymentProvider {

    public static final String KEY = "stripe";
    private static final String API_BASE = "https://api.stripe.com/v1";
    static final long SIGNATURE_TOLERANCE_SECONDS = 300;

    private final String secretKey;
    private final String webhookSecret;
    private final String priceIdPro;
    private final String webBaseUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public StripeProvider(String secretKey, String webhookSecret, String priceIdPro,
                          String webBaseUrl, ObjectMapper objectMapper) {
        this.secretKey = trim(secretKey);
        this.webhookSecret = trim(webhookSecret);
        this.priceIdPro = trim(priceIdPro);
        this.webBaseUrl = Hmac.blank(webBaseUrl) ? "http://localhost:3000" : webBaseUrl.trim();
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10)).build();
    }

    @Override public String providerKey() { return KEY; }

    @Override
    public boolean isConfigured() {
        return !Hmac.blank(secretKey) && !Hmac.blank(webhookSecret);
    }

    @Override
    public CheckoutSession createOrder(CreateOrderRequest request) {
        Map<String, String> form = baseForm(request);
        form.put("mode", "payment");
        form.put("line_items[0][quantity]", "1");
        form.put("line_items[0][price_data][currency]", request.currency().toLowerCase());
        form.put("line_items[0][price_data][unit_amount]", String.valueOf(request.amountMinor()));
        form.put("line_items[0][price_data][product_data][name]",
                request.description() != null ? request.description() : "Shilp template");
        return createSession(request, form);
    }

    @Override
    public CheckoutSession createSubscription(CreateOrderRequest request) {
        if (Hmac.blank(priceIdPro)) {
            throw new IllegalStateException(
                    "STRIPE_PRICE_ID_PRO is not configured for subscriptions");
        }
        Map<String, String> form = baseForm(request);
        form.put("mode", "subscription");
        form.put("line_items[0][quantity]", "1");
        form.put("line_items[0][price]", priceIdPro);
        form.put("subscription_data[metadata][user_id]", request.userId().toString());
        if (request.planKey() != null) {
            form.put("subscription_data[metadata][plan_key]", request.planKey());
        }
        if (request.templateKey() != null) {
            form.put("subscription_data[metadata][template_key]", request.templateKey());
        }
        return createSession(request, form);
    }

    private Map<String, String> baseForm(CreateOrderRequest request) {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("success_url", webBaseUrl + "/dashboard/billing?checkout=success");
        form.put("cancel_url", webBaseUrl + "/dashboard/billing?checkout=cancelled");
        form.put("client_reference_id", request.transactionId().toString());
        form.put("metadata[user_id]", request.userId().toString());
        form.put("metadata[transaction_id]", request.transactionId().toString());
        if (request.templateKey() != null) form.put("metadata[template_key]", request.templateKey());
        if (request.planKey() != null) form.put("metadata[plan_key]", request.planKey());
        if (!Hmac.blank(request.userEmail())) form.put("customer_email", request.userEmail());
        return form;
    }

    private CheckoutSession createSession(CreateOrderRequest request, Map<String, String> form) {
        JsonNode response = postForm("/checkout/sessions", form, request.idempotencyKey());
        String sessionId = response.path("id").asText(null);
        String url = response.path("url").asText(null);
        if (Hmac.blank(sessionId) || Hmac.blank(url)) {
            throw new IllegalStateException("Stripe checkout session returned no id/url");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerOrderId", sessionId);
        payload.put("checkoutUrl", url);
        return new CheckoutSession(sessionId, null, payload);
    }

    @Override
    public void cancelSubscription(String providerSubscriptionId) {
        if (Hmac.blank(providerSubscriptionId) || !isConfigured()) {
            return;
        }
        postForm("/subscriptions/" + providerSubscriptionId,
                Map.of("cancel_at_period_end", "true"), null);
    }

    @Override
    public boolean verifyWebhookSignature(String rawBody, Map<String, String> headers) {
        return verifyWebhookSignature(rawBody, headers, Instant.now());
    }

    boolean verifyWebhookSignature(String rawBody, Map<String, String> headers, Instant now) {
        if (Hmac.blank(webhookSecret) || rawBody == null) {
            return false;
        }
        String header = Hmac.header(headers, "stripe-signature");
        if (Hmac.blank(header)) {
            return false;
        }
        String timestamp = null;
        String signature = null;
        for (String part : header.split(",")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length != 2) continue;
            if (kv[0].equals("t")) timestamp = kv[1];
            if (kv[0].equals("v1") && signature == null) signature = kv[1];
        }
        if (timestamp == null || signature == null) {
            return false;
        }
        long ts;
        try {
            ts = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            return false;
        }
        if (Math.abs(now.getEpochSecond() - ts) > SIGNATURE_TOLERANCE_SECONDS) {
            return false;
        }
        String expected = Hmac.hmacSha256Hex(webhookSecret, timestamp + "." + rawBody);
        return Hmac.signaturesEqual(expected, signature);
    }

    @Override
    public NormalizedWebhookEvent parseWebhook(String rawBody, Map<String, String> headers) {
        try {
            JsonNode root = objectMapper.readTree(rawBody);
            String eventId = root.path("id").asText(null);
            String type = root.path("type").asText("");
            JsonNode object = root.path("data").path("object");
            JsonNode metadata = object.path("metadata");

            switch (type) {
                case "checkout.session.completed" -> {
                    boolean subscriptionMode = "subscription".equals(text(object, "mode"));
                    return new NormalizedWebhookEvent(eventId,
                            subscriptionMode ? WebhookEventType.SUBSCRIPTION_ACTIVATED
                                    : WebhookEventType.PAYMENT_SUCCEEDED,
                            text(object, "id"),
                            text(object, "payment_intent"),
                            text(object, "subscription"),
                            longOrNull(object, "amount_total"),
                            upper(text(object, "currency")),
                            null, null,
                            uuid(text(metadata, "user_id")),
                            text(metadata, "plan_key"),
                            text(metadata, "template_key"),
                            "stripe:" + type);
                }
                case "invoice.paid" -> {
                    JsonNode line = object.path("lines").path("data").path(0);
                    return new NormalizedWebhookEvent(eventId,
                            WebhookEventType.SUBSCRIPTION_RENEWED,
                            null,
                            text(object, "payment_intent"),
                            subscriptionId(object),
                            longOrNull(object, "amount_paid"),
                            upper(text(object, "currency")),
                            epochSeconds(line.path("period"), "start"),
                            epochSeconds(line.path("period"), "end"),
                            uuid(text(metadata, "user_id")),
                            text(metadata, "plan_key"),
                            text(metadata, "template_key"),
                            "stripe:" + type);
                }
                case "invoice.payment_failed" -> {
                    return new NormalizedWebhookEvent(eventId,
                            WebhookEventType.PAYMENT_FAILED_SUBSCRIPTION,
                            null, text(object, "payment_intent"), subscriptionId(object),
                            longOrNull(object, "amount_due"), upper(text(object, "currency")),
                            null, null, null, null, null, "stripe:" + type);
                }
                case "customer.subscription.deleted" -> {
                    return new NormalizedWebhookEvent(eventId,
                            WebhookEventType.SUBSCRIPTION_EXPIRED,
                            null, null, text(object, "id"),
                            null, null,
                            epochSeconds(object, "current_period_start"),
                            epochSeconds(object, "current_period_end"),
                            uuid(text(metadata, "user_id")),
                            text(metadata, "plan_key"),
                            text(metadata, "template_key"),
                            "stripe:" + type);
                }
                case "customer.subscription.updated" -> {
                    String status = text(object, "status");
                    boolean cancelAtPeriodEnd = object.path("cancel_at_period_end").asBoolean(false);
                    WebhookEventType mapped;
                    if ("active".equals(status) || "trialing".equals(status)) {
                        mapped = cancelAtPeriodEnd
                                ? WebhookEventType.SUBSCRIPTION_CANCELLED
                                : WebhookEventType.SUBSCRIPTION_RENEWED;
                    } else if ("past_due".equals(status) || "unpaid".equals(status)) {
                        mapped = WebhookEventType.PAYMENT_FAILED_SUBSCRIPTION;
                    } else if ("canceled".equals(status)) {
                        mapped = WebhookEventType.SUBSCRIPTION_EXPIRED;
                    } else {
                        return NormalizedWebhookEvent.ignored(eventId, "stripe:" + type + ":" + status);
                    }
                    return new NormalizedWebhookEvent(eventId, mapped,
                            null, null, text(object, "id"),
                            null, null,
                            epochSeconds(object, "current_period_start"),
                            epochSeconds(object, "current_period_end"),
                            uuid(text(metadata, "user_id")),
                            text(metadata, "plan_key"),
                            text(metadata, "template_key"),
                            "stripe:" + type);
                }
                case "charge.refunded" -> {
                    return new NormalizedWebhookEvent(eventId,
                            WebhookEventType.REFUND,
                            null, text(object, "payment_intent"), null,
                            longOrNull(object, "amount_refunded"),
                            upper(text(object, "currency")),
                            null, null, null, null, null, "stripe:" + type);
                }
                default -> {
                    return NormalizedWebhookEvent.ignored(eventId, "stripe:" + type);
                }
            }
        } catch (Exception e) {
            throw new IllegalArgumentException("Unparseable Stripe webhook body", e);
        }
    }

    /** Newer Stripe API versions nest the subscription id under parent. */
    private static String subscriptionId(JsonNode invoice) {
        String direct = text(invoice, "subscription");
        if (direct != null) return direct;
        return text(invoice.path("parent").path("subscription_details"), "subscription");
    }

    private JsonNode postForm(String path, Map<String, String> form, String idempotencyKey) {
        try {
            StringBuilder body = new StringBuilder();
            for (Map.Entry<String, String> entry : form.entrySet()) {
                if (!body.isEmpty()) body.append('&');
                body.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
                        .append('=')
                        .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
            }
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(API_BASE + path))
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + secretKey)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()));
            if (!Hmac.blank(idempotencyKey)) {
                builder.header("Idempotency-Key", idempotencyKey);
            }
            HttpResponse<String> response =
                    httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException(
                        "Stripe API error (HTTP " + response.statusCode() + ")");
            }
            return objectMapper.readTree(response.body());
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Stripe API call failed", e);
        }
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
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

    private static String upper(String value) {
        return value == null ? null : value.toUpperCase();
    }

    private static UUID uuid(String value) {
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
