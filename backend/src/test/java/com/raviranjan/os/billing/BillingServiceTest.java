package com.raviranjan.os.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.controller.SuperAdminBillingController;
import com.raviranjan.os.domain.entity.AuditLog;
import com.raviranjan.os.domain.entity.BillingTransaction;
import com.raviranjan.os.domain.entity.Coupon;
import com.raviranjan.os.domain.entity.Entitlement;
import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.PortfolioPublication;
import com.raviranjan.os.domain.entity.Subscription;
import com.raviranjan.os.domain.entity.SubscriptionPlan;
import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.entity.WebhookEvent;
import com.raviranjan.os.domain.enums.BillingEnums.BillingPurpose;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementSource;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementStatus;
import com.raviranjan.os.domain.enums.BillingEnums.PlanInterval;
import com.raviranjan.os.domain.enums.BillingEnums.SubscriptionStatus;
import com.raviranjan.os.domain.enums.BillingEnums.TransactionStatus;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import com.raviranjan.os.domain.enums.TemplateStatus;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.billing.BillingDtos.CheckoutRequest;
import com.raviranjan.os.dto.billing.BillingDtos.CheckoutResponse;
import com.raviranjan.os.dto.billing.BillingDtos.CouponRequest;
import com.raviranjan.os.dto.billing.BillingDtos.GrantEntitlementRequest;
import com.raviranjan.os.dto.template.TemplateDtos.SelectTemplateRequest;
import com.raviranjan.os.exception.BillingException;
import com.raviranjan.os.exception.EntitlementRequiredException;
import com.raviranjan.os.repository.AnalyticsEventRepository;
import com.raviranjan.os.repository.AuditLogRepository;
import com.raviranjan.os.repository.BillingTransactionRepository;
import com.raviranjan.os.repository.ContactInquiryRepository;
import com.raviranjan.os.repository.CouponRepository;
import com.raviranjan.os.repository.EntitlementRepository;
import com.raviranjan.os.repository.PortfolioPublicationRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.SubscriptionPlanRepository;
import com.raviranjan.os.repository.SubscriptionRepository;
import com.raviranjan.os.repository.TemplateRepository;
import com.raviranjan.os.repository.TemplateVersionRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.repository.UserTemplatePreferenceRepository;
import com.raviranjan.os.repository.WebhookEventRepository;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.BillingService;
import com.raviranjan.os.service.DefaultTemplateEntitlementService;
import com.raviranjan.os.service.PortfolioService;
import com.raviranjan.os.service.PortfolioSnapshotBuilder;
import com.raviranjan.os.service.TemplateService;
import com.raviranjan.os.service.billing.BillingProviderRegistry;
import com.raviranjan.os.service.billing.PaymentProvider;
import com.raviranjan.os.service.billing.RazorpayProvider;
import com.raviranjan.os.service.billing.SandboxProvider;
import com.raviranjan.os.service.billing.StripeProvider;
import com.raviranjan.os.service.security.ContactModerationService;
import com.raviranjan.os.service.security.ContactRateLimiter;
import com.raviranjan.os.service.security.ContactValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Phase 6 billing core: server-side pricing, sandbox simulate through
 * the verified-webhook pipeline, replay idempotency, permanent vs
 * subscription entitlements, refund revocation, coupons, unconfigured
 * 503, already-entitled 409 and super-admin authorization.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BillingServiceTest {

    @Mock TemplateRepository templateRepository;
    @Mock SubscriptionPlanRepository planRepository;
    @Mock CouponRepository couponRepository;
    @Mock BillingTransactionRepository transactionRepository;
    @Mock EntitlementRepository entitlementRepository;
    @Mock SubscriptionRepository subscriptionRepository;
    @Mock WebhookEventRepository webhookEventRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock UserRepository userRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final List<BillingTransaction> transactions = new ArrayList<>();
    private final List<Entitlement> entitlements = new ArrayList<>();
    private final List<Subscription> subscriptions = new ArrayList<>();
    private final List<Coupon> coupons = new ArrayList<>();
    private final List<WebhookEvent> webhookEvents = new ArrayList<>();
    private final List<AuditLog> auditLogs = new ArrayList<>();
    private final Map<String, Template> templates = new HashMap<>();
    private final Map<String, SubscriptionPlan> plans = new HashMap<>();

    private final UUID userId = UUID.randomUUID();
    private DefaultTemplateEntitlementService entitlementService;
    private BillingService billing;

    @BeforeEach
    void setUp() {
        templates.put("showcase-default", template("showcase-default",
                TemplatePricingType.FREE, null));
        templates.put("editorial", template("editorial",
                TemplatePricingType.ONE_TIME, new BigDecimal("499.00")));
        templates.put("technical-engineer", template("technical-engineer",
                TemplatePricingType.SUBSCRIPTION, new BigDecimal("199.00")));
        SubscriptionPlan plan = new SubscriptionPlan();
        plan.setId(UUID.randomUUID());
        plan.setPlanKey(SubscriptionPlan.PRO_MONTHLY);
        plan.setName("Pro Monthly");
        plan.setAmountMinor(19900L);
        plan.setCurrency("INR");
        plan.setInterval(PlanInterval.MONTH);
        plan.setActive(true);
        plans.put(plan.getPlanKey(), plan);

        when(templateRepository.findByKey(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(templates.get(inv.getArgument(0))));
        when(planRepository.findByPlanKey(anyString()))
                .thenAnswer(inv -> Optional.ofNullable(plans.get(inv.getArgument(0))));

        when(transactionRepository.save(any(BillingTransaction.class))).thenAnswer(inv -> {
            BillingTransaction t = inv.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            if (!transactions.contains(t)) transactions.add(t);
            return t;
        });
        when(transactionRepository.findById(any(UUID.class))).thenAnswer(inv ->
                transactions.stream().filter(t -> t.getId().equals(inv.getArgument(0))).findFirst());
        when(transactionRepository.findByIdempotencyKey(anyString())).thenAnswer(inv ->
                transactions.stream()
                        .filter(t -> t.getIdempotencyKey().equals(inv.getArgument(0))).findFirst());
        when(transactionRepository.findFirstByProviderAndProviderOrderIdOrderByCreatedAtDesc(
                anyString(), anyString())).thenAnswer(inv -> transactions.stream()
                .filter(t -> t.getProvider().equals(inv.getArgument(0))
                        && inv.getArgument(1).equals(t.getProviderOrderId())).findFirst());
        when(transactionRepository.findFirstByProviderAndProviderPaymentIdOrderByCreatedAtDesc(
                anyString(), anyString())).thenAnswer(inv -> transactions.stream()
                .filter(t -> t.getProvider().equals(inv.getArgument(0))
                        && inv.getArgument(1).equals(t.getProviderPaymentId())).findFirst());
        when(transactionRepository.findFirstByProviderAndProviderSubscriptionIdOrderByCreatedAtDesc(
                anyString(), anyString())).thenAnswer(inv -> transactions.stream()
                .filter(t -> t.getProvider().equals(inv.getArgument(0))
                        && inv.getArgument(1).equals(t.getProviderSubscriptionId())).findFirst());
        when(transactionRepository.findTop20ByUserIdOrderByCreatedAtDesc(any(UUID.class)))
                .thenAnswer(inv -> transactions.stream()
                        .filter(t -> t.getUserId().equals(inv.getArgument(0))).toList());
        when(transactionRepository.findTop100ByOrderByCreatedAtDesc())
                .thenAnswer(inv -> List.copyOf(transactions));

        when(entitlementRepository.save(any(Entitlement.class))).thenAnswer(inv -> {
            Entitlement e = inv.getArgument(0);
            if (e.getId() == null) e.setId(UUID.randomUUID());
            if (!entitlements.contains(e)) entitlements.add(e);
            return e;
        });
        when(entitlementRepository.findById(any(UUID.class))).thenAnswer(inv ->
                entitlements.stream().filter(e -> e.getId().equals(inv.getArgument(0))).findFirst());
        when(entitlementRepository.findByUserIdOrderByGrantedAtDesc(any(UUID.class)))
                .thenAnswer(inv -> entitlements.stream()
                        .filter(e -> e.getUserId().equals(inv.getArgument(0))).toList());
        when(entitlementRepository.findByUserIdAndTemplateKeyAndStatus(
                any(UUID.class), anyString(), any())).thenAnswer(inv -> entitlements.stream()
                .filter(e -> e.getUserId().equals(inv.getArgument(0))
                        && inv.getArgument(1).equals(e.getTemplateKey())
                        && e.getStatus() == inv.getArgument(2)).toList());
        when(entitlementRepository.findByUserIdAndSourceAndStatus(
                any(UUID.class), any(), any())).thenAnswer(inv -> entitlements.stream()
                .filter(e -> e.getUserId().equals(inv.getArgument(0))
                        && e.getSource() == inv.getArgument(1)
                        && e.getStatus() == inv.getArgument(2)).toList());
        when(entitlementRepository.findByTransactionId(any(UUID.class))).thenAnswer(inv ->
                entitlements.stream()
                        .filter(e -> inv.getArgument(0).equals(e.getTransactionId())).toList());
        when(entitlementRepository.findTop100ByOrderByGrantedAtDesc())
                .thenAnswer(inv -> List.copyOf(entitlements));

        when(subscriptionRepository.save(any(Subscription.class))).thenAnswer(inv -> {
            Subscription s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            if (!subscriptions.contains(s)) subscriptions.add(s);
            return s;
        });
        when(subscriptionRepository.findByUserIdOrderByCreatedAtDesc(any(UUID.class)))
                .thenAnswer(inv -> subscriptions.stream()
                        .filter(s -> s.getUserId().equals(inv.getArgument(0)))
                        .sorted(Comparator.comparing(Subscription::getCreatedAt).reversed())
                        .toList());
        when(subscriptionRepository.findFirstByUserIdOrderByCreatedAtDesc(any(UUID.class)))
                .thenAnswer(inv -> subscriptions.stream()
                        .filter(s -> s.getUserId().equals(inv.getArgument(0))).findFirst());
        when(subscriptionRepository.findFirstByProviderAndProviderSubscriptionIdOrderByCreatedAtDesc(
                anyString(), anyString())).thenAnswer(inv -> subscriptions.stream()
                .filter(s -> s.getProvider().equals(inv.getArgument(0))
                        && inv.getArgument(1).equals(s.getProviderSubscriptionId())).findFirst());
        when(subscriptionRepository.findTop100ByOrderByCreatedAtDesc())
                .thenAnswer(inv -> List.copyOf(subscriptions));

        when(couponRepository.save(any(Coupon.class))).thenAnswer(inv -> {
            Coupon c = inv.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            if (!coupons.contains(c)) coupons.add(c);
            return c;
        });
        when(couponRepository.findById(any(UUID.class))).thenAnswer(inv ->
                coupons.stream().filter(c -> c.getId().equals(inv.getArgument(0))).findFirst());
        when(couponRepository.findByCodeIgnoreCase(anyString())).thenAnswer(inv ->
                coupons.stream()
                        .filter(c -> c.getCode().equalsIgnoreCase(inv.getArgument(0))).findFirst());
        when(couponRepository.existsByCodeIgnoreCase(anyString())).thenAnswer(inv ->
                coupons.stream().anyMatch(c -> c.getCode().equalsIgnoreCase(inv.getArgument(0))));
        when(couponRepository.findAllByOrderByCreatedAtDesc())
                .thenAnswer(inv -> List.copyOf(coupons));

        when(webhookEventRepository.save(any(WebhookEvent.class))).thenAnswer(inv -> {
            WebhookEvent w = inv.getArgument(0);
            if (w.getId() == null) w.setId(UUID.randomUUID());
            if (!webhookEvents.contains(w)) webhookEvents.add(w);
            return w;
        });
        when(webhookEventRepository.existsByProviderAndEventId(anyString(), anyString()))
                .thenAnswer(inv -> webhookEvents.stream()
                        .anyMatch(w -> w.getProvider().equals(inv.getArgument(0))
                                && w.getEventId().equals(inv.getArgument(1))));

        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(inv -> {
            AuditLog log = inv.getArgument(0);
            if (log.getId() == null) log.setId(UUID.randomUUID());
            auditLogs.add(log);
            return log;
        });
        when(userRepository.findById(any(UUID.class))).thenAnswer(inv -> {
            User user = new User();
            user.setId(inv.getArgument(0));
            user.setUsername("alice");
            user.setEmail("alice@example.com");
            user.setStatus(UserStatus.ACTIVE);
            return Optional.of(user);
        });

        entitlementService = new DefaultTemplateEntitlementService(
                entitlementRepository, subscriptionRepository);
        billing = newBilling(sandboxRegistry());
    }

    private Template template(String key, TemplatePricingType pricing, BigDecimal price) {
        Template template = new Template();
        template.setId(UUID.randomUUID());
        template.setKey(key);
        template.setName(key);
        template.setPricingType(pricing);
        template.setPriceAmount(price);
        template.setCurrency("INR");
        template.setStatus(TemplateStatus.PUBLISHED);
        return template;
    }

    private BillingProviderRegistry sandboxRegistry() {
        SandboxProvider sandbox = new SandboxProvider(true, null, objectMapper);
        Map<String, PaymentProvider> byKey = Map.of(
                SandboxProvider.KEY, sandbox,
                RazorpayProvider.KEY, new RazorpayProvider(null, null, null, null, objectMapper),
                StripeProvider.KEY, new StripeProvider(null, null, null, null, objectMapper));
        return new BillingProviderRegistry(sandbox, byKey);
    }

    private BillingProviderRegistry unconfiguredRegistry() {
        Map<String, PaymentProvider> byKey = Map.of(
                SandboxProvider.KEY, new SandboxProvider(false, null, objectMapper),
                RazorpayProvider.KEY, new RazorpayProvider(null, null, null, null, objectMapper),
                StripeProvider.KEY, new StripeProvider(null, null, null, null, objectMapper));
        return new BillingProviderRegistry(null, byKey);
    }

    private BillingService newBilling(BillingProviderRegistry registry) {
        return new BillingService(templateRepository, planRepository, couponRepository,
                transactionRepository, entitlementRepository, subscriptionRepository,
                webhookEventRepository, auditLogRepository, userRepository,
                entitlementService, registry);
    }

    private CheckoutResponse checkoutEditorial(String idempotencyKey) {
        return billing.checkout(userId, "alice@example.com",
                new CheckoutRequest("editorial", null, null, null), idempotencyKey);
    }

    /** Signed sandbox webhook JSON for an arbitrary event type. */
    private BillingService.WebhookResult sendSandboxEvent(String eventId, String type,
                                                          BillingTransaction transaction)
            throws Exception {
        String body = """
                {"eventId":"%s","type":"%s","providerOrderId":"%s",
                 "providerPaymentId":"%s","providerSubscriptionId":"%s",
                 "amountMinor":%d,"currency":"INR","userId":"%s"}
                """.formatted(eventId, type, transaction.getProviderOrderId(),
                transaction.getProviderPaymentId(), transaction.getProviderSubscriptionId(),
                transaction.getAmountMinor(), userId);
        String signature = PaymentProviderSignatureTest.hmac(
                SandboxProvider.DEV_ONLY_SECRET, body);
        return billing.processWebhook("sandbox", body,
                Map.of(SandboxProvider.SIGNATURE_HEADER, signature));
    }

    // ---------------------------------------------------------------
    // Checkout + pricing
    // ---------------------------------------------------------------

    @Test
    void checkoutUsesServerPriceAndIgnoresClientAmount() {
        CheckoutResponse response = billing.checkout(userId, "alice@example.com",
                new CheckoutRequest("editorial", null, null, 1L), "key-1");
        assertEquals(49900L, response.amountMinor(),
                "₹499.00 major units become 49900 paise; client amountMinor=1 ignored");
        assertEquals("INR", response.currency());
        assertEquals("sandbox", response.provider());
        assertTrue(response.sandbox());
        assertEquals("CREATED", response.status());
        assertEquals(SandboxProvider.SIMULATE_URL, response.checkout().get("simulateUrl"));
        assertNotNull(response.checkout().get("providerOrderId"));
        assertTrue(entitlements.isEmpty(),
                "checkout alone never grants; only the verified webhook does");
        assertFalse(entitlementService.isEntitled(userId, templates.get("editorial")));
    }

    @Test
    void checkoutIdempotencyKeyReturnsExistingTransaction() {
        CheckoutResponse first = checkoutEditorial("same-key");
        CheckoutResponse second = checkoutEditorial("same-key");
        assertEquals(first.transactionId(), second.transactionId());
        assertEquals(1, transactions.size());
    }

    @Test
    void checkoutUnconfiguredIs503NeverFakeSuccess() {
        BillingService unconfigured = newBilling(unconfiguredRegistry());
        BillingException error = assertThrows(BillingException.class, () ->
                unconfigured.checkout(userId, "alice@example.com",
                        new CheckoutRequest("editorial", null, null, null), "key-x"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
        assertEquals("PAYMENTS_NOT_CONFIGURED", error.getCode());
        assertTrue(transactions.isEmpty());
        var overview = unconfigured.overview(userId);
        assertFalse(overview.providerConfigured());
        assertNull(overview.provider());
        assertFalse(overview.sandbox());
    }

    @Test
    void checkoutFreeTemplateRejected() {
        BillingException error = assertThrows(BillingException.class, () ->
                billing.checkout(userId, "alice@example.com",
                        new CheckoutRequest("showcase-default", null, null, null), "key-f"));
        assertEquals("TEMPLATE_IS_FREE", error.getCode());
    }

    // ---------------------------------------------------------------
    // Simulate / webhook grant path
    // ---------------------------------------------------------------

    @Test
    void simulateGrantsPermanentEntitlementAndReplayIsIdempotent() {
        CheckoutResponse checkout = checkoutEditorial("key-2");
        var overview = billing.simulateSandboxPayment(userId, checkout.transactionId());
        assertEquals(1, entitlements.size());
        Entitlement entitlement = entitlements.get(0);
        assertEquals("editorial", entitlement.getTemplateKey());
        assertEquals(EntitlementSource.ONE_TIME_PURCHASE, entitlement.getSource());
        assertEquals(EntitlementStatus.ACTIVE, entitlement.getStatus());
        assertNull(entitlement.getExpiresAt(), "one-time purchase is permanent");
        assertEquals(TransactionStatus.PAID, transactions.get(0).getStatus());
        assertTrue(entitlementService.isEntitled(userId, templates.get("editorial")));
        assertEquals(1, overview.entitlements().size());
        assertEquals("PAID", overview.transactions().get(0).status());
        assertTrue(overview.providerConfigured());
        assertTrue(overview.sandbox());
        assertTrue(auditLogs.stream()
                .anyMatch(l -> l.getAction().equals("ENTITLEMENT_GRANTED")));

        // Simulating again is a webhook replay: still exactly one grant.
        billing.simulateSandboxPayment(userId, checkout.transactionId());
        assertEquals(1, entitlements.size());
    }

    @Test
    void webhookReplayReturnsDuplicateAndGrantsOnce() throws Exception {
        CheckoutResponse checkout = checkoutEditorial("key-3");
        BillingTransaction transaction = transactions.get(0);
        assertEquals(checkout.transactionId(), transaction.getId());
        assertEquals("processed",
                sendSandboxEvent("evt-replay", "PAYMENT_SUCCEEDED", transaction).status());
        assertEquals("duplicate",
                sendSandboxEvent("evt-replay", "PAYMENT_SUCCEEDED", transaction).status());
        assertEquals(1, entitlements.size());
    }

    @Test
    void invalidWebhookSignatureIs401AndGrantsNothing() {
        checkoutEditorial("key-4");
        BillingTransaction transaction = transactions.get(0);
        String body = "{\"eventId\":\"evt-bad\",\"type\":\"PAYMENT_SUCCEEDED\","
                + "\"providerOrderId\":\"" + transaction.getProviderOrderId() + "\"}";
        BillingException error = assertThrows(BillingException.class, () ->
                billing.processWebhook("sandbox", body,
                        Map.of(SandboxProvider.SIGNATURE_HEADER, "deadbeef")));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        assertEquals("INVALID_WEBHOOK_SIGNATURE", error.getCode());
        assertTrue(entitlements.isEmpty());
        assertEquals(TransactionStatus.CREATED, transaction.getStatus());
    }

    @Test
    void amountMismatchWebhookRejected() throws Exception {
        checkoutEditorial("key-5");
        BillingTransaction transaction = transactions.get(0);
        String body = "{\"eventId\":\"evt-amt\",\"type\":\"PAYMENT_SUCCEEDED\","
                + "\"providerOrderId\":\"" + transaction.getProviderOrderId()
                + "\",\"amountMinor\":1,\"currency\":\"INR\"}";
        String signature = PaymentProviderSignatureTest.hmac(
                SandboxProvider.DEV_ONLY_SECRET, body);
        BillingException error = assertThrows(BillingException.class, () ->
                billing.processWebhook("sandbox", body,
                        Map.of(SandboxProvider.SIGNATURE_HEADER, signature)));
        assertEquals("AMOUNT_MISMATCH", error.getCode());
        assertTrue(entitlements.isEmpty());
    }

    @Test
    void alreadyEntitledOneTimeCheckoutIs409() {
        CheckoutResponse checkout = checkoutEditorial("key-6");
        billing.simulateSandboxPayment(userId, checkout.transactionId());
        BillingException error = assertThrows(BillingException.class,
                () -> checkoutEditorial("key-6b"));
        assertEquals(HttpStatus.CONFLICT, error.getStatus());
        assertEquals("ALREADY_ENTITLED", error.getCode());
    }

    @Test
    void refundRevokesOneTimeEntitlement() throws Exception {
        CheckoutResponse checkout = checkoutEditorial("key-7");
        billing.simulateSandboxPayment(userId, checkout.transactionId());
        assertTrue(entitlementService.isEntitled(userId, templates.get("editorial")));

        sendSandboxEvent("evt-refund", "REFUND", transactions.get(0));
        assertEquals(TransactionStatus.REFUNDED, transactions.get(0).getStatus());
        assertEquals(EntitlementStatus.REVOKED, entitlements.get(0).getStatus());
        assertFalse(entitlementService.isEntitled(userId, templates.get("editorial")));
        assertTrue(auditLogs.stream()
                .anyMatch(l -> l.getAction().equals("ENTITLEMENT_REVOKED_REFUND")));
    }

    // ---------------------------------------------------------------
    // Subscriptions
    // ---------------------------------------------------------------

    @Test
    void subscriptionCheckoutEntitlesSubscriptionTemplates() {
        CheckoutResponse checkout = billing.checkout(userId, "alice@example.com",
                new CheckoutRequest("technical-engineer", null, null, null), "key-sub");
        assertEquals(19900L, checkout.amountMinor());
        assertEquals(BillingPurpose.SUBSCRIPTION, transactions.get(0).getPurpose());
        assertEquals(SubscriptionPlan.PRO_MONTHLY, transactions.get(0).getPlanKey());
        assertFalse(entitlementService.isEntitled(userId, templates.get("technical-engineer")));

        var overview = billing.simulateSandboxPayment(userId, checkout.transactionId());
        assertEquals(1, subscriptions.size());
        Subscription subscription = subscriptions.get(0);
        assertEquals(SubscriptionStatus.ACTIVE, subscription.getStatus());
        assertTrue(subscription.getCurrentPeriodEnd().isAfter(Instant.now()));
        assertTrue(entitlementService.isEntitled(userId, templates.get("technical-engineer")));
        assertEquals(1, entitlements.size());
        assertNull(entitlements.get(0).getTemplateKey(),
                "plan-level subscription entitlement row");
        assertEquals(EntitlementSource.SUBSCRIPTION, entitlements.get(0).getSource());
        assertEquals(subscription.getCurrentPeriodEnd(), entitlements.get(0).getExpiresAt());
        assertNotNull(overview.subscription());
        assertEquals("pro-monthly", overview.subscription().planKey());
        assertEquals("ACTIVE", overview.subscription().status());

        // Second subscription checkout while active = 409.
        BillingException error = assertThrows(BillingException.class, () ->
                billing.checkout(userId, "alice@example.com",
                        new CheckoutRequest(null, "pro-monthly", null, null), "key-sub2"));
        assertEquals("ALREADY_SUBSCRIBED", error.getCode());
    }

    @Test
    void cancelAtPeriodEndKeepsAccessUntilPeriodEnd() {
        CheckoutResponse checkout = billing.checkout(userId, "alice@example.com",
                new CheckoutRequest(null, "pro-monthly", null, null), "key-cancel");
        billing.simulateSandboxPayment(userId, checkout.transactionId());
        var cancelled = billing.cancelSubscription(userId);
        assertTrue(cancelled.cancelAtPeriodEnd());
        assertTrue(entitlementService.isEntitled(userId, templates.get("technical-engineer")),
                "access continues until the paid period ends");
    }

    @Test
    void expiredSubscriptionBlocksSelectButOneTimeSurvivesAndSnapshotStaysLive()
            throws Exception {
        // Own editorial permanently + technical-engineer via subscription.
        CheckoutResponse oneTime = checkoutEditorial("key-exp-1");
        billing.simulateSandboxPayment(userId, oneTime.transactionId());
        CheckoutResponse sub = billing.checkout(userId, "alice@example.com",
                new CheckoutRequest("technical-engineer", null, null, null), "key-exp-2");
        billing.simulateSandboxPayment(userId, sub.transactionId());
        assertTrue(entitlementService.isEntitled(userId, templates.get("technical-engineer")));

        BillingTransaction subTransaction = transactions.stream()
                .filter(t -> t.getPurpose() == BillingPurpose.SUBSCRIPTION)
                .findFirst().orElseThrow();
        sendSandboxEvent("evt-expired", "SUBSCRIPTION_EXPIRED", subTransaction);

        assertEquals(SubscriptionStatus.EXPIRED, subscriptions.get(0).getStatus());
        assertFalse(entitlementService.isEntitled(userId, templates.get("technical-engineer")),
                "expired subscription loses subscription-template access");
        assertTrue(entitlementService.isEntitled(userId, templates.get("editorial")),
                "permanent one-time purchase survives subscription expiry");

        // Selection of the subscription template is now blocked (Phase 5 gate).
        TemplateService templateService = new TemplateService(templateRepository,
                mock(TemplateVersionRepository.class),
                mock(UserTemplatePreferenceRepository.class),
                mock(PortfolioRepository.class), auditLogRepository, entitlementService);
        assertThrows(EntitlementRequiredException.class, () ->
                templateService.selectTemplate(userId,
                        new SelectTemplateRequest("technical-engineer", null)));

        // But the already-published snapshot stays live: public serving
        // never consults entitlements.
        User alice = new User();
        alice.setId(userId);
        alice.setUsername("alice");
        alice.setEmail("alice@example.com");
        alice.setStatus(UserStatus.ACTIVE);
        Portfolio portfolio = new Portfolio();
        portfolio.setId(UUID.randomUUID());
        portfolio.setOwnerId(userId);
        portfolio.setStatus(PortfolioStatus.PUBLISHED);
        portfolio.setTemplateKey("technical-engineer");
        PortfolioPublication publication = new PortfolioPublication();
        publication.setId(UUID.randomUUID());
        publication.setOwnerId(userId);
        publication.setPortfolioId(portfolio.getId());
        publication.setPayload("{\"username\":\"alice\","
                + "\"templateKey\":\"technical-engineer\",\"themeOptions\":{},"
                + "\"publishedAt\":\"2026-12-27T00:00:00Z\",\"profile\":null,"
                + "\"projects\":[],\"experiences\":[],\"education\":[],\"skills\":[],"
                + "\"achievements\":[],\"certifications\":[],\"socialLinks\":[]}");
        UserRepository users = mock(UserRepository.class);
        when(users.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(alice));
        PortfolioRepository portfolios = mock(PortfolioRepository.class);
        when(portfolios.findFirstByOwnerIdOrderByIsDefaultDescCreatedAtAsc(userId)).thenReturn(Optional.of(portfolio));
        PortfolioPublicationRepository publications =
                mock(PortfolioPublicationRepository.class);
        when(publications.findFirstByPortfolioIdOrderByPublishedAtDesc(portfolio.getId()))
                .thenReturn(Optional.of(publication));
        PortfolioService portfolioService = new PortfolioService(users,
                mock(ProfileRepository.class), portfolios, publications,
                mock(ContactInquiryRepository.class),
                mock(AnalyticsEventRepository.class),
                mock(PortfolioSnapshotBuilder.class), new ContactValidator(),
                new ContactRateLimiter(null, 100, 600),
                mock(ContactModerationService.class), templateService,
                new ObjectMapper().findAndRegisterModules());
        var publicPage = portfolioService.getPublic("alice", "127.0.0.1", null);
        assertEquals("technical-engineer", publicPage.templateKey(),
                "published snapshot remains live after subscription expiry");
    }

    // ---------------------------------------------------------------
    // Coupons
    // ---------------------------------------------------------------

    private Coupon coupon(String code, Integer percentOff, Long amountOffMinor) {
        Coupon coupon = new Coupon();
        coupon.setId(UUID.randomUUID());
        coupon.setCode(code);
        coupon.setPercentOff(percentOff);
        coupon.setAmountOffMinor(amountOffMinor);
        coupon.setCurrency("INR");
        coupon.setActive(true);
        coupons.add(coupon);
        return coupon;
    }

    @Test
    void couponMathPercentAndAmountFloorZero() {
        coupon("SAVE20", 20, null);
        CheckoutResponse percent = billing.checkout(userId, "alice@example.com",
                new CheckoutRequest("editorial", null, "save20", null), "key-c1");
        assertEquals(39920L, percent.amountMinor(), "20% off 49900");
        assertEquals("SAVE20", transactions.get(0).getCouponCode());
        assertEquals(0, coupons.get(0).getRedeemedCount(),
                "redemption counts only on the PAID webhook, not checkout");

        billing.simulateSandboxPayment(userId, percent.transactionId());
        assertEquals(1, coupons.get(0).getRedeemedCount());

        UUID otherUser = UUID.randomUUID();
        coupon("FLAT600", null, 60000L);
        CheckoutResponse floored = billing.checkout(otherUser, "bob@example.com",
                new CheckoutRequest("editorial", null, "FLAT600", null), "key-c2");
        assertEquals(0L, floored.amountMinor(), "discount floors at zero");
    }

    @Test
    void couponExpiryAndMaxRedemptionsEnforced() {
        Coupon expired = coupon("OLD10", 10, null);
        expired.setExpiresAt(Instant.now().minus(1, ChronoUnit.DAYS));
        BillingException expiredError = assertThrows(BillingException.class, () ->
                billing.checkout(userId, "alice@example.com",
                        new CheckoutRequest("editorial", null, "OLD10", null), "key-c3"));
        assertEquals("COUPON_EXPIRED", expiredError.getCode());

        Coupon exhausted = coupon("GONE10", 10, null);
        exhausted.setMaxRedemptions(2);
        exhausted.setRedeemedCount(2);
        BillingException exhaustedError = assertThrows(BillingException.class, () ->
                billing.checkout(userId, "alice@example.com",
                        new CheckoutRequest("editorial", null, "GONE10", null), "key-c4"));
        assertEquals("COUPON_EXHAUSTED", exhaustedError.getCode());

        BillingException unknownError = assertThrows(BillingException.class, () ->
                billing.checkout(userId, "alice@example.com",
                        new CheckoutRequest("editorial", null, "NOPE10", null), "key-c5"));
        assertEquals("COUPON_INVALID", unknownError.getCode());
    }

    // ---------------------------------------------------------------
    // Super-admin
    // ---------------------------------------------------------------

    private Authentication authentication(UserPrincipal principal) {
        return new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
    }

    @Test
    void superAdminBillingRejectsRegularUser() {
        SuperAdminBillingController controller = new SuperAdminBillingController(billing);
        UserPrincipal user = new UserPrincipal(userId, "alice", "alice@example.com",
                "hash", true, UserPrincipal.TYPE_USER,
                List.of(new SimpleGrantedAuthority("ROLE_USER")));
        Authentication auth = authentication(user);
        assertThrows(AccessDeniedException.class, () -> controller.transactions(auth));
        assertThrows(AccessDeniedException.class, () -> controller.subscriptions(auth));
        assertThrows(AccessDeniedException.class, () -> controller.entitlements(auth));
        assertThrows(AccessDeniedException.class, () -> controller.coupons(auth));
        assertThrows(AccessDeniedException.class, () -> controller.grant(
                new GrantEntitlementRequest(userId, "editorial", null), auth));
        assertThrows(AccessDeniedException.class,
                () -> controller.revoke(UUID.randomUUID(), auth));
    }

    @Test
    void adminGrantRevokeAndCouponCrud() {
        var granted = billing.grantEntitlement("admin",
                new GrantEntitlementRequest(userId, "editorial", null));
        assertEquals("ADMIN_GRANT", granted.source());
        assertTrue(entitlementService.isEntitled(userId, templates.get("editorial")));

        var revoked = billing.revokeEntitlement("admin", granted.id());
        assertEquals("REVOKED", revoked.status());
        assertFalse(entitlementService.isEntitled(userId, templates.get("editorial")));
        assertTrue(auditLogs.stream()
                .anyMatch(l -> l.getAction().equals("ENTITLEMENT_GRANTED_ADMIN")));
        assertTrue(auditLogs.stream()
                .anyMatch(l -> l.getAction().equals("ENTITLEMENT_REVOKED_ADMIN")));

        var created = billing.createCoupon("admin", new CouponRequest(
                "launch25", 25, null, "inr", 100, null, true));
        assertEquals("LAUNCH25", created.code());
        assertEquals(25, created.percentOff());
        var updated = billing.updateCoupon("admin", created.id(), new CouponRequest(
                null, null, 10000L, null, null, null, null));
        assertNull(updated.percentOff());
        assertEquals(10000L, updated.amountOffMinor());
        var deleted = billing.deleteCoupon("admin", created.id());
        assertFalse(deleted.active());
        assertEquals(1, billing.adminCoupons().size());
    }

    @Test
    void simulateIs404WhenSandboxNotActive() {
        BillingService unconfigured = newBilling(unconfiguredRegistry());
        assertThrows(com.raviranjan.os.exception.ResourceNotFoundException.class, () ->
                unconfigured.simulateSandboxPayment(userId, UUID.randomUUID()));
    }
}
