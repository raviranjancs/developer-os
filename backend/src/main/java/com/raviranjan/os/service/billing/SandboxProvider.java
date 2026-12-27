package com.raviranjan.os.service.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.domain.entity.BillingTransaction;
import com.raviranjan.os.domain.enums.BillingEnums.BillingPurpose;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Dev/test-only fake payment provider (Phase 6). It never charges anyone:
 * checkout returns a {@code simulateUrl}, and
 * {@code POST /api/v1/me/billing/sandbox/simulate} builds a signed
 * webhook and pushes it through the exact same verified-webhook pipeline
 * as Razorpay/Stripe, so the grant path under test is identical.
 *
 * <p>Hard guard: the sandbox is refused whenever the {@code prod}
 * profile is active, even if SHILP_BILLING_SANDBOX=true. It is enabled
 * only for dev/test profiles or an explicit SHILP_BILLING_SANDBOX=true
 * outside prod. The default secret is a clearly-labelled dev-only value.
 */
public class SandboxProvider implements PaymentProvider {

    public static final String KEY = "sandbox";
    public static final String SIGNATURE_HEADER = "x-sandbox-signature";
    public static final String DEV_ONLY_SECRET = "shilp-sandbox-dev-only-secret-do-not-use-in-prod";
    public static final String SIMULATE_URL = "/api/v1/me/billing/sandbox/simulate";

    private final boolean enabled;
    private final String secret;
    private final ObjectMapper objectMapper;

    public SandboxProvider(boolean enabled, String secret, ObjectMapper objectMapper) {
        this.enabled = enabled;
        this.secret = Hmac.blank(secret) ? DEV_ONLY_SECRET : secret.trim();
        this.objectMapper = objectMapper;
    }

    /**
     * Sandbox may run only outside prod: dev/test profile, or the
     * explicit flag. A prod profile always wins (refused).
     */
    public static boolean isAllowed(Collection<String> activeProfiles, boolean sandboxFlag) {
        if (activeProfiles != null && activeProfiles.contains("prod")) {
            return false;
        }
        if (sandboxFlag) {
            return true;
        }
        return activeProfiles != null
                && (activeProfiles.contains("dev") || activeProfiles.contains("test"));
    }

    @Override public String providerKey() { return KEY; }
    @Override public boolean isConfigured() { return enabled; }
    @Override public boolean isSandbox() { return true; }

    @Override
    public CheckoutSession createOrder(CreateOrderRequest request) {
        requireEnabled();
        String orderId = "sandbox_order_" + UUID.randomUUID();
        return new CheckoutSession(orderId, null, payload(orderId));
    }

    @Override
    public CheckoutSession createSubscription(CreateOrderRequest request) {
        requireEnabled();
        String subscriptionId = "sandbox_sub_" + UUID.randomUUID();
        return new CheckoutSession(subscriptionId, subscriptionId, payload(subscriptionId));
    }

    private Map<String, Object> payload(String providerOrderId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("providerOrderId", providerOrderId);
        payload.put("simulateUrl", SIMULATE_URL);
        payload.put("instructions",
                "SANDBOX ONLY: no real payment. POST {transactionId} to simulateUrl "
                        + "to simulate a successful verified webhook.");
        return payload;
    }

    @Override
    public boolean verifyWebhookSignature(String rawBody, Map<String, String> headers) {
        if (!enabled || rawBody == null) {
            return false;
        }
        String signature = Hmac.header(headers, SIGNATURE_HEADER);
        return Hmac.signaturesEqual(Hmac.hmacSha256Hex(secret, rawBody), signature);
    }

    @Override
    public NormalizedWebhookEvent parseWebhook(String rawBody, Map<String, String> headers) {
        try {
            JsonNode node = objectMapper.readTree(rawBody);
            String eventId = text(node, "eventId");
            WebhookEventType type;
            try {
                type = WebhookEventType.valueOf(text(node, "type"));
            } catch (Exception e) {
                return NormalizedWebhookEvent.ignored(eventId, "sandbox:unknown-type");
            }
            return new NormalizedWebhookEvent(
                    eventId, type,
                    text(node, "providerOrderId"),
                    text(node, "providerPaymentId"),
                    text(node, "providerSubscriptionId"),
                    node.hasNonNull("amountMinor") ? node.get("amountMinor").asLong() : null,
                    text(node, "currency"),
                    instant(node, "periodStart"),
                    instant(node, "periodEnd"),
                    uuid(node, "userId"),
                    text(node, "planKey"),
                    text(node, "templateKey"),
                    "sandbox:" + type.name());
        } catch (Exception e) {
            throw new IllegalArgumentException("Unparseable sandbox webhook body", e);
        }
    }

    /**
     * Build the signed success webhook for a transaction. The event id is
     * deterministic per transaction, so simulating twice is a replay and
     * grants exactly once.
     */
    public SignedWebhook buildSimulatedSuccessWebhook(BillingTransaction transaction) {
        requireEnabled();
        boolean subscription = transaction.getPurpose() == BillingPurpose.SUBSCRIPTION;
        Instant now = Instant.now();
        ObjectNode node = objectMapper.createObjectNode();
        node.put("eventId", "sandbox_evt_" + transaction.getId());
        node.put("type", subscription
                ? WebhookEventType.SUBSCRIPTION_ACTIVATED.name()
                : WebhookEventType.PAYMENT_SUCCEEDED.name());
        node.put("providerOrderId", transaction.getProviderOrderId());
        node.put("providerPaymentId", "sandbox_pay_" + transaction.getId());
        if (transaction.getProviderSubscriptionId() != null) {
            node.put("providerSubscriptionId", transaction.getProviderSubscriptionId());
        }
        node.put("amountMinor", transaction.getAmountMinor());
        node.put("currency", transaction.getCurrency());
        if (subscription) {
            node.put("periodStart", now.toString());
            node.put("periodEnd", now.plus(30, ChronoUnit.DAYS).toString());
        }
        node.put("userId", transaction.getUserId().toString());
        if (transaction.getPlanKey() != null) node.put("planKey", transaction.getPlanKey());
        if (transaction.getTemplateKey() != null) node.put("templateKey", transaction.getTemplateKey());
        String body = node.toString();
        return new SignedWebhook(body, Map.of(SIGNATURE_HEADER, Hmac.hmacSha256Hex(secret, body)));
    }

    public record SignedWebhook(String rawBody, Map<String, String> headers) {}

    private void requireEnabled() {
        if (!enabled) {
            throw new IllegalStateException(
                    "Sandbox billing is disabled (never available in the prod profile).");
        }
    }

    private static String text(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.get(field).asText() : null;
    }

    private static Instant instant(JsonNode node, String field) {
        String value = text(node, field);
        return value == null ? null : Instant.parse(value);
    }

    private static UUID uuid(JsonNode node, String field) {
        String value = text(node, field);
        try {
            return value == null ? null : UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
