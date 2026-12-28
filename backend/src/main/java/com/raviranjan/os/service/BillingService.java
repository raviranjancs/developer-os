package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.AuditLog;
import com.raviranjan.os.domain.entity.BillingTransaction;
import com.raviranjan.os.domain.entity.Coupon;
import com.raviranjan.os.domain.entity.Entitlement;
import com.raviranjan.os.domain.entity.Subscription;
import com.raviranjan.os.domain.entity.SubscriptionPlan;
import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.entity.WebhookEvent;
import com.raviranjan.os.domain.enums.BillingEnums.BillingPurpose;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementSource;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementStatus;
import com.raviranjan.os.domain.enums.BillingEnums.SubscriptionStatus;
import com.raviranjan.os.domain.enums.BillingEnums.TransactionStatus;
import com.raviranjan.os.domain.enums.BillingEnums.WebhookEventStatus;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import com.raviranjan.os.domain.enums.TemplateStatus;
import com.raviranjan.os.dto.billing.BillingDtos.AdminEntitlementDto;
import com.raviranjan.os.dto.billing.BillingDtos.AdminSubscriptionDto;
import com.raviranjan.os.dto.billing.BillingDtos.AdminTransactionDto;
import com.raviranjan.os.dto.billing.BillingDtos.BillingOverviewDto;
import com.raviranjan.os.dto.billing.BillingDtos.CheckoutRequest;
import com.raviranjan.os.dto.billing.BillingDtos.CheckoutResponse;
import com.raviranjan.os.dto.billing.BillingDtos.CouponDto;
import com.raviranjan.os.dto.billing.BillingDtos.CouponRequest;
import com.raviranjan.os.dto.billing.BillingDtos.EntitlementDto;
import com.raviranjan.os.dto.billing.BillingDtos.GrantEntitlementRequest;
import com.raviranjan.os.dto.billing.BillingDtos.SubscriptionDto;
import com.raviranjan.os.dto.billing.BillingDtos.TransactionDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.BillingException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AuditLogRepository;
import com.raviranjan.os.repository.BillingTransactionRepository;
import com.raviranjan.os.repository.CouponRepository;
import com.raviranjan.os.repository.EntitlementRepository;
import com.raviranjan.os.repository.SubscriptionPlanRepository;
import com.raviranjan.os.repository.SubscriptionRepository;
import com.raviranjan.os.repository.TemplateRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.repository.WebhookEventRepository;
import com.raviranjan.os.service.billing.BillingProviderRegistry;
import com.raviranjan.os.service.billing.PaymentProvider;
import com.raviranjan.os.service.billing.PaymentProvider.CheckoutSession;
import com.raviranjan.os.service.billing.PaymentProvider.CreateOrderRequest;
import com.raviranjan.os.service.billing.PaymentProvider.NormalizedWebhookEvent;
import com.raviranjan.os.service.billing.SandboxProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Phase 6 billing core: checkout, verified-webhook processing,
 * entitlements, subscriptions, coupons and super-admin billing.
 *
 * <p>Security invariants:
 * <ul>
 *   <li>Owner always comes from the JWT principal (controllers pass it).</li>
 *   <li>Prices are computed server-side from template/plan rows; any
 *       client-sent amount is ignored. Template {@code priceAmount} is
 *       in MAJOR units (₹499.00) and converted to minor units (49900
 *       paise) here; plans already store minor units.</li>
 *   <li>Entitlements are granted ONLY from signature-verified webhooks
 *       (or audited super-admin grants) — never from a frontend
 *       redirect/callback.</li>
 *   <li>Webhook replays dedupe on unique (provider, event_id).</li>
 *   <li>Unconfigured payments = 503 PAYMENTS_NOT_CONFIGURED, never a
 *       fake success.</li>
 * </ul>
 */
@Service
@Transactional
public class BillingService {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);
    private static final Pattern COUPON_CODE = Pattern.compile("^[A-Z0-9][A-Z0-9_-]{2,49}$");
    private static final Pattern CURRENCY = Pattern.compile("^[A-Z]{3}$");

    private final TemplateRepository templateRepository;
    private final SubscriptionPlanRepository planRepository;
    private final CouponRepository couponRepository;
    private final BillingTransactionRepository transactionRepository;
    private final EntitlementRepository entitlementRepository;
    private final SubscriptionRepository subscriptionRepository;
    private final WebhookEventRepository webhookEventRepository;
    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final TemplateEntitlementService entitlementService;
    private final BillingProviderRegistry providers;

    public BillingService(TemplateRepository templateRepository,
                          SubscriptionPlanRepository planRepository,
                          CouponRepository couponRepository,
                          BillingTransactionRepository transactionRepository,
                          EntitlementRepository entitlementRepository,
                          SubscriptionRepository subscriptionRepository,
                          WebhookEventRepository webhookEventRepository,
                          AuditLogRepository auditLogRepository,
                          UserRepository userRepository,
                          TemplateEntitlementService entitlementService,
                          BillingProviderRegistry providers) {
        this.templateRepository = templateRepository;
        this.planRepository = planRepository;
        this.couponRepository = couponRepository;
        this.transactionRepository = transactionRepository;
        this.entitlementRepository = entitlementRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.entitlementService = entitlementService;
        this.providers = providers;
    }

    /** Phase 4: portfolio lock reconciliation on entitlement changes. */
    private PortfolioScopeService portfolioScopeService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setPortfolioScopeService(PortfolioScopeService portfolioScopeService) {
        this.portfolioScopeService = portfolioScopeService;
    }

    private void reconcilePortfolios(UUID userId) {
        if (portfolioScopeService != null && userId != null) {
            portfolioScopeService.reconcile(userId);
        }
    }

    public record WebhookResult(String status) {}

    // ---------------------------------------------------------------
    // Owner overview + checkout
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public BillingOverviewDto overview(UUID userId) {
        Instant now = Instant.now();
        List<EntitlementDto> entitlements = entitlementRepository
                .findByUserIdOrderByGrantedAtDesc(userId).stream()
                .map(e -> toDto(e, now)).toList();
        SubscriptionDto subscription = subscriptionRepository
                .findFirstByUserIdOrderByCreatedAtDesc(userId)
                .map(BillingService::toDto).orElse(null);
        List<TransactionDto> transactions = transactionRepository
                .findTop20ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(BillingService::toDto).toList();
        return new BillingOverviewDto(
                providers.providerConfigured(), providers.providerKey(),
                providers.sandboxActive(), entitlements, subscription, transactions);
    }

    public CheckoutResponse checkout(UUID userId, String userEmail,
                                     CheckoutRequest request, String idempotencyKeyHeader) {
        if (request == null) {
            throw new BadRequestException("Checkout details are required.");
        }
        boolean hasTemplate = !blank(request.templateKey());
        boolean hasPlan = !blank(request.planKey());
        if (hasTemplate == hasPlan) {
            throw new BadRequestException("Provide exactly one of templateKey or planKey.");
        }
        String idempotencyKey = blank(idempotencyKeyHeader)
                ? "chk_" + UUID.randomUUID() : idempotencyKeyHeader.trim();
        if (idempotencyKey.length() > 200) {
            throw new BadRequestException("Idempotency-Key is too long.");
        }
        var existing = transactionRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            BillingTransaction transaction = existing.get();
            if (!transaction.getUserId().equals(userId)) {
                throw new BillingException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_CONFLICT",
                        "This Idempotency-Key was already used.");
            }
            return checkoutResponse(transaction, null);
        }

        PaymentProvider provider = providers.selected();
        if (provider == null || !provider.isConfigured()) {
            throw BillingException.paymentsNotConfigured();
        }

        Instant now = Instant.now();
        BillingPurpose purpose;
        String templateKey = null;
        String planKey = null;
        long amountMinor;
        String currency;
        String description;

        if (hasTemplate) {
            Template template = requirePublishedTemplate(request.templateKey().trim());
            if (template.getPricingType() == TemplatePricingType.FREE) {
                throw new BillingException(HttpStatus.BAD_REQUEST, "TEMPLATE_IS_FREE",
                        "Template '" + template.getKey() + "' is free; no checkout needed.");
            }
            if (template.getPriceAmount() == null) {
                throw new BillingException(HttpStatus.BAD_REQUEST, "PRICE_NOT_CONFIGURED",
                        "Template '" + template.getKey() + "' has no price configured.");
            }
            templateKey = template.getKey();
            // priceAmount is MAJOR units (499.00 INR) -> minor (49900).
            amountMinor = majorToMinor(template.getPriceAmount());
            currency = template.getCurrency();
            description = "Shilp template: " + template.getName();
            if (template.getPricingType() == TemplatePricingType.ONE_TIME) {
                purpose = BillingPurpose.TEMPLATE_PURCHASE;
                if (entitlementService.isEntitled(userId, template)) {
                    throw BillingException.alreadyEntitled(templateKey);
                }
            } else {
                purpose = BillingPurpose.SUBSCRIPTION;
                planKey = SubscriptionPlan.PRO_MONTHLY;
                requireNoActiveSubscription(userId, now);
            }
        } else {
            planKey = request.planKey().trim();
            SubscriptionPlan plan = planRepository.findByPlanKey(planKey)
                    .filter(SubscriptionPlan::isActive)
                    .orElseThrow(() -> new ResourceNotFoundException("Plan not found"));
            purpose = BillingPurpose.SUBSCRIPTION;
            amountMinor = plan.getAmountMinor();
            currency = plan.getCurrency();
            description = "Shilp " + plan.getName();
            requireNoActiveSubscription(userId, now);
        }
        if (amountMinor <= 0) {
            throw new BillingException(HttpStatus.BAD_REQUEST, "PRICE_NOT_CONFIGURED",
                    "Price must be greater than zero to check out.");
        }

        String couponCode = null;
        if (!blank(request.couponCode())) {
            Coupon coupon = couponRepository
                    .findByCodeIgnoreCase(request.couponCode().trim())
                    .orElseThrow(() -> new BillingException(HttpStatus.BAD_REQUEST,
                            "COUPON_INVALID", "Coupon code is not valid."));
            amountMinor = applyCoupon(amountMinor, coupon, currency, now);
            couponCode = coupon.getCode();
        }

        BillingTransaction transaction = new BillingTransaction();
        transaction.setUserId(userId);
        transaction.setProvider(provider.providerKey());
        transaction.setAmountMinor(amountMinor);
        transaction.setCurrency(currency);
        transaction.setStatus(TransactionStatus.CREATED);
        transaction.setPurpose(purpose);
        transaction.setTemplateKey(templateKey);
        transaction.setPlanKey(planKey);
        transaction.setCouponCode(couponCode);
        transaction.setIdempotencyKey(idempotencyKey);
        transaction = transactionRepository.save(transaction);

        CreateOrderRequest orderRequest = new CreateOrderRequest(
                transaction.getId(), userId, userEmail, amountMinor, currency,
                purpose.name(), templateKey, planKey, idempotencyKey, description);
        CheckoutSession session;
        try {
            session = purpose == BillingPurpose.SUBSCRIPTION
                    ? provider.createSubscription(orderRequest)
                    : provider.createOrder(orderRequest);
        } catch (RuntimeException e) {
            transaction.setStatus(TransactionStatus.FAILED);
            transactionRepository.save(transaction);
            log.warn("[billing] Provider '{}' checkout failed for transaction {}: {}",
                    provider.providerKey(), transaction.getId(), e.getMessage());
            throw new BillingException(HttpStatus.BAD_GATEWAY, "PROVIDER_ERROR",
                    "The payment provider could not start checkout. Please try again.");
        }
        transaction.setProviderOrderId(session.providerOrderId());
        transaction.setProviderSubscriptionId(session.providerSubscriptionId());
        transaction = transactionRepository.save(transaction);
        return checkoutResponse(transaction, session);
    }

    private void requireNoActiveSubscription(UUID userId, Instant now) {
        boolean active = subscriptionRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream().anyMatch(s -> s.grantsAccess(now));
        if (active) {
            throw new BillingException(HttpStatus.CONFLICT, "ALREADY_SUBSCRIBED",
                    "You already have an active subscription.");
        }
    }

    private CheckoutResponse checkoutResponse(BillingTransaction transaction,
                                              CheckoutSession session) {
        Map<String, Object> checkout = new LinkedHashMap<>();
        checkout.put("providerOrderId", transaction.getProviderOrderId());
        Map<String, Object> payload = session != null ? session.checkoutPayload() : Map.of();
        Object keyId = payload.get("keyId");
        if (keyId == null) {
            PaymentProvider provider = providers.webhookProvider(transaction.getProvider());
            keyId = provider != null ? provider.publicKeyId() : null;
        }
        if (keyId != null) checkout.put("keyId", keyId);
        if (payload.get("checkoutUrl") != null) {
            checkout.put("checkoutUrl", payload.get("checkoutUrl"));
        }
        Object simulateUrl = payload.get("simulateUrl");
        if (simulateUrl == null && SandboxProvider.KEY.equals(transaction.getProvider())
                && providers.sandboxActive()) {
            simulateUrl = SandboxProvider.SIMULATE_URL;
        }
        if (simulateUrl != null) checkout.put("simulateUrl", simulateUrl);
        return new CheckoutResponse(
                transaction.getId(), transaction.getProvider(),
                SandboxProvider.KEY.equals(transaction.getProvider()),
                transaction.getAmountMinor(), transaction.getCurrency(),
                transaction.getStatus().name(), checkout);
    }

    /** Cancel at period end: access continues until currentPeriodEnd. */
    public SubscriptionDto cancelSubscription(UUID userId) {
        Instant now = Instant.now();
        Subscription subscription = subscriptionRepository
                .findByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(s -> s.getStatus() == SubscriptionStatus.ACTIVE
                        || s.getStatus() == SubscriptionStatus.PAST_DUE)
                .findFirst()
                .orElseThrow(() -> new BillingException(HttpStatus.CONFLICT,
                        "NO_ACTIVE_SUBSCRIPTION", "No active subscription to cancel."));
        PaymentProvider provider = providers.webhookProvider(subscription.getProvider());
        if (provider != null && !blank(subscription.getProviderSubscriptionId())) {
            try {
                provider.cancelSubscription(subscription.getProviderSubscriptionId());
            } catch (RuntimeException e) {
                log.warn("[billing] Provider cancel failed for subscription {}: {}",
                        subscription.getId(), e.getMessage());
                throw new BillingException(HttpStatus.BAD_GATEWAY, "PROVIDER_ERROR",
                        "The payment provider could not cancel the subscription.");
            }
        }
        subscription.setCancelAtPeriodEnd(true);
        subscription = subscriptionRepository.save(subscription);
        audit(userId.toString(), "SUBSCRIPTION_CANCEL_REQUESTED", "Subscription",
                subscription.getId().toString(), null,
                "plan=" + subscription.getPlanKey()
                        + " periodEnd=" + subscription.getCurrentPeriodEnd(), userId);
        return toDto(subscription);
    }

    /**
     * Sandbox-only: simulate a successful payment by pushing a signed
     * webhook through the same verified pipeline as real providers.
     * 404 unless the sandbox provider is the active checkout provider.
     */
    public BillingOverviewDto simulateSandboxPayment(UUID userId, UUID transactionId) {
        if (!providers.sandboxActive()
                || !(providers.selected() instanceof SandboxProvider sandbox)) {
            throw new ResourceNotFoundException("Not found");
        }
        BillingTransaction transaction = transactionId == null ? null
                : transactionRepository.findById(transactionId).orElse(null);
        if (transaction == null || !transaction.getUserId().equals(userId)) {
            throw new ResourceNotFoundException("Transaction not found");
        }
        if (!SandboxProvider.KEY.equals(transaction.getProvider())) {
            throw new BadRequestException("Only sandbox transactions can be simulated.");
        }
        SandboxProvider.SignedWebhook signed = sandbox.buildSimulatedSuccessWebhook(transaction);
        processWebhook(SandboxProvider.KEY, signed.rawBody(), signed.headers());
        return overview(userId);
    }

    // ---------------------------------------------------------------
    // Webhooks: the ONLY grant path (plus audited admin grants)
    // ---------------------------------------------------------------

    public WebhookResult processWebhook(String providerKey, String rawBody,
                                        Map<String, String> headers) {
        PaymentProvider provider = providers.webhookProvider(providerKey);
        if (provider == null) {
            if (providers.isKnownProvider(providerKey)) {
                throw BillingException.paymentsNotConfigured();
            }
            throw new ResourceNotFoundException("Unknown payment provider");
        }
        if (!provider.verifyWebhookSignature(rawBody, headers)) {
            log.warn("[billing] Rejected webhook for '{}': bad signature",
                    provider.providerKey());
            throw BillingException.invalidWebhookSignature();
        }
        NormalizedWebhookEvent event;
        try {
            event = provider.parseWebhook(rawBody, headers);
        } catch (RuntimeException e) {
            throw new BillingException(HttpStatus.BAD_REQUEST,
                    "INVALID_WEBHOOK_PAYLOAD", "Webhook payload could not be parsed.");
        }
        if (blank(event.eventId())) {
            throw new BillingException(HttpStatus.BAD_REQUEST,
                    "INVALID_WEBHOOK_PAYLOAD", "Webhook event id is missing.");
        }
        if (webhookEventRepository.existsByProviderAndEventId(
                provider.providerKey(), event.eventId())) {
            return new WebhookResult("duplicate");
        }
        WebhookEvent record = new WebhookEvent();
        record.setProvider(provider.providerKey());
        record.setEventId(event.eventId());
        record.setEventType(event.type().name());
        record.setStatus(WebhookEventStatus.PROCESSED);
        record.setProcessedAt(Instant.now());
        try {
            webhookEventRepository.save(record);
        } catch (DataIntegrityViolationException e) {
            return new WebhookResult("duplicate");
        }

        boolean handled = handleEvent(provider.providerKey(), event);
        if (!handled) {
            record.setStatus(WebhookEventStatus.IGNORED);
            webhookEventRepository.save(record);
            return new WebhookResult("ignored");
        }
        return new WebhookResult("processed");
    }

    /** @return false when the event references nothing we know (ignored). */
    private boolean handleEvent(String providerKey, NormalizedWebhookEvent event) {
        String principal = "billing-webhook:" + providerKey;
        BillingTransaction transaction = findTransaction(providerKey, event);
        switch (event.type()) {
            case IGNORED -> {
                return false;
            }
            case PAYMENT_SUCCEEDED -> {
                if (transaction == null) return false;
                verifyAmount(transaction, event);
                if (transaction.getPurpose() == BillingPurpose.SUBSCRIPTION) {
                    activateSubscription(providerKey, event, transaction, principal);
                } else {
                    markPaid(transaction, event);
                    grantOneTime(transaction, principal);
                }
                return true;
            }
            case SUBSCRIPTION_ACTIVATED, SUBSCRIPTION_RENEWED -> {
                return activateSubscription(providerKey, event, transaction, principal);
            }
            case PAYMENT_FAILED -> {
                if (transaction == null) return false;
                if (transaction.getStatus() == TransactionStatus.CREATED) {
                    transaction.setStatus(TransactionStatus.FAILED);
                    transaction.setWebhookRef(event.eventId());
                    transactionRepository.save(transaction);
                }
                return true;
            }
            case PAYMENT_FAILED_SUBSCRIPTION -> {
                Subscription subscription = findSubscription(providerKey, event, transaction);
                if (subscription == null) return false;
                subscription.setStatus(SubscriptionStatus.PAST_DUE);
                subscriptionRepository.save(subscription);
                reconcilePortfolios(subscription.getUserId());
                audit(principal, "SUBSCRIPTION_PAST_DUE", "Subscription",
                        subscription.getId().toString(), null,
                        "plan=" + subscription.getPlanKey(), subscription.getUserId());
                return true;
            }
            case REFUND -> {
                if (transaction == null) return false;
                transaction.setStatus(TransactionStatus.REFUNDED);
                transaction.setWebhookRef(event.eventId());
                transactionRepository.save(transaction);
                for (Entitlement entitlement
                        : entitlementRepository.findByTransactionId(transaction.getId())) {
                    if (entitlement.getStatus() == EntitlementStatus.ACTIVE) {
                        entitlement.setStatus(EntitlementStatus.REVOKED);
                        entitlementRepository.save(entitlement);
                        audit(principal, "ENTITLEMENT_REVOKED_REFUND", "Entitlement",
                                entitlement.getId().toString(), "ACTIVE",
                                "template=" + entitlement.getTemplateKey() + " status=REVOKED",
                                entitlement.getUserId());
                    }
                }
                return true;
            }
            case SUBSCRIPTION_CANCELLED -> {
                Subscription subscription = findSubscription(providerKey, event, transaction);
                if (subscription == null) return false;
                subscription.setStatus(SubscriptionStatus.CANCELLED);
                subscription.setCancelAtPeriodEnd(true);
                if (event.periodEnd() != null) {
                    subscription.setCurrentPeriodEnd(event.periodEnd());
                }
                subscriptionRepository.save(subscription);
                reconcilePortfolios(subscription.getUserId());
                audit(principal, "SUBSCRIPTION_CANCELLED", "Subscription",
                        subscription.getId().toString(), null,
                        "plan=" + subscription.getPlanKey()
                                + " accessUntil=" + subscription.getCurrentPeriodEnd(),
                        subscription.getUserId());
                return true;
            }
            case SUBSCRIPTION_EXPIRED -> {
                Subscription subscription = findSubscription(providerKey, event, transaction);
                if (subscription == null) return false;
                subscription.setStatus(SubscriptionStatus.EXPIRED);
                subscription.setCancelAtPeriodEnd(false);
                subscriptionRepository.save(subscription);
                expireSubscriptionEntitlements(subscription.getUserId(), principal);
                reconcilePortfolios(subscription.getUserId()); // downgrade locks extras
                audit(principal, "SUBSCRIPTION_EXPIRED", "Subscription",
                        subscription.getId().toString(), null,
                        "plan=" + subscription.getPlanKey(), subscription.getUserId());
                return true;
            }
        }
        return false;
    }

    private BillingTransaction findTransaction(String providerKey,
                                               NormalizedWebhookEvent event) {
        if (!blank(event.providerOrderId())) {
            var found = transactionRepository
                    .findFirstByProviderAndProviderOrderIdOrderByCreatedAtDesc(
                            providerKey, event.providerOrderId());
            if (found.isPresent()) return found.get();
        }
        if (!blank(event.providerPaymentId())) {
            var found = transactionRepository
                    .findFirstByProviderAndProviderPaymentIdOrderByCreatedAtDesc(
                            providerKey, event.providerPaymentId());
            if (found.isPresent()) return found.get();
        }
        if (!blank(event.providerSubscriptionId())) {
            var found = transactionRepository
                    .findFirstByProviderAndProviderSubscriptionIdOrderByCreatedAtDesc(
                            providerKey, event.providerSubscriptionId());
            if (found.isPresent()) return found.get();
        }
        return null;
    }

    private Subscription findSubscription(String providerKey, NormalizedWebhookEvent event,
                                          BillingTransaction transaction) {
        if (!blank(event.providerSubscriptionId())) {
            var found = subscriptionRepository
                    .findFirstByProviderAndProviderSubscriptionIdOrderByCreatedAtDesc(
                            providerKey, event.providerSubscriptionId());
            if (found.isPresent()) return found.get();
        }
        if (transaction != null) {
            return subscriptionRepository.findByUserIdOrderByCreatedAtDesc(
                    transaction.getUserId()).stream().findFirst().orElse(null);
        }
        return null;
    }

    /** One-time purchases must match the server-computed amount exactly. */
    private void verifyAmount(BillingTransaction transaction, NormalizedWebhookEvent event) {
        if (transaction.getPurpose() != BillingPurpose.TEMPLATE_PURCHASE) {
            return;
        }
        if (event.amountMinor() != null
                && event.amountMinor() != transaction.getAmountMinor()) {
            log.warn("[billing] Amount mismatch on transaction {}: expected {} got {}",
                    transaction.getId(), transaction.getAmountMinor(), event.amountMinor());
            throw new BillingException(HttpStatus.BAD_REQUEST, "AMOUNT_MISMATCH",
                    "Paid amount does not match the checkout amount.");
        }
        if (!blank(event.currency())
                && !event.currency().equalsIgnoreCase(transaction.getCurrency())) {
            throw new BillingException(HttpStatus.BAD_REQUEST, "AMOUNT_MISMATCH",
                    "Paid currency does not match the checkout currency.");
        }
    }

    /** CREATED/FAILED -> PAID once; coupon redemption counts only here. */
    private boolean markPaid(BillingTransaction transaction, NormalizedWebhookEvent event) {
        if (transaction.getStatus() == TransactionStatus.PAID) {
            return false;
        }
        transaction.setStatus(TransactionStatus.PAID);
        if (!blank(event.providerPaymentId())) {
            transaction.setProviderPaymentId(event.providerPaymentId());
        }
        if (!blank(event.providerSubscriptionId())
                && blank(transaction.getProviderSubscriptionId())) {
            transaction.setProviderSubscriptionId(event.providerSubscriptionId());
        }
        transaction.setWebhookRef(event.eventId());
        transactionRepository.save(transaction);
        if (!blank(transaction.getCouponCode())) {
            couponRepository.findByCodeIgnoreCase(transaction.getCouponCode())
                    .ifPresent(coupon -> {
                        coupon.setRedeemedCount(coupon.getRedeemedCount() + 1);
                        couponRepository.save(coupon);
                    });
        }
        return true;
    }

    private void grantOneTime(BillingTransaction transaction, String principal) {
        boolean alreadyGranted = entitlementRepository
                .findByTransactionId(transaction.getId()).stream()
                .anyMatch(e -> e.getStatus() == EntitlementStatus.ACTIVE
                        && transaction.getTemplateKey() != null
                        && transaction.getTemplateKey().equals(e.getTemplateKey()));
        if (alreadyGranted) {
            return;
        }
        Entitlement entitlement = new Entitlement();
        entitlement.setUserId(transaction.getUserId());
        entitlement.setTemplateKey(transaction.getTemplateKey());
        entitlement.setSource(EntitlementSource.ONE_TIME_PURCHASE);
        entitlement.setStatus(EntitlementStatus.ACTIVE);
        entitlement.setGrantedAt(Instant.now());
        entitlement.setExpiresAt(null); // permanent
        entitlement.setTransactionId(transaction.getId());
        entitlement = entitlementRepository.save(entitlement);
        audit(principal, "ENTITLEMENT_GRANTED", "Entitlement",
                entitlement.getId().toString(), null,
                "template=" + entitlement.getTemplateKey()
                        + " source=ONE_TIME_PURCHASE permanent",
                entitlement.getUserId());
    }

    /**
     * Create/extend the subscription + its plan-level entitlement row
     * (templateKey null, expires at period end). SUBSCRIPTION templates
     * are entitled through the subscription check in
     * DefaultTemplateEntitlementService.
     */
    private boolean activateSubscription(String providerKey, NormalizedWebhookEvent event,
                                         BillingTransaction transaction, String principal) {
        Subscription subscription = findSubscription(providerKey, event, transaction);
        UUID userId = transaction != null ? transaction.getUserId()
                : subscription != null ? subscription.getUserId() : event.userId();
        if (userId == null) {
            return false;
        }
        String planKey = transaction != null && !blank(transaction.getPlanKey())
                ? transaction.getPlanKey()
                : subscription != null ? subscription.getPlanKey()
                : !blank(event.planKey()) ? event.planKey() : SubscriptionPlan.PRO_MONTHLY;
        Instant now = Instant.now();
        Instant periodStart = event.periodStart() != null ? event.periodStart() : now;
        Instant periodEnd = event.periodEnd() != null
                ? event.periodEnd() : periodStart.plus(30, ChronoUnit.DAYS);

        if (subscription == null) {
            subscription = new Subscription();
            subscription.setUserId(userId);
            subscription.setProvider(providerKey);
        }
        subscription.setPlanKey(planKey);
        if (!blank(event.providerSubscriptionId())) {
            subscription.setProviderSubscriptionId(event.providerSubscriptionId());
        } else if (transaction != null && !blank(transaction.getProviderSubscriptionId())) {
            subscription.setProviderSubscriptionId(transaction.getProviderSubscriptionId());
        }
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setCurrentPeriodStart(periodStart);
        subscription.setCurrentPeriodEnd(periodEnd);
        subscription.setCancelAtPeriodEnd(false);
        subscription = subscriptionRepository.save(subscription);

        if (transaction != null) {
            markPaid(transaction, event);
        } else {
            // Renewal with no checkout transaction: record the payment.
            BillingTransaction renewal = new BillingTransaction();
            renewal.setUserId(userId);
            renewal.setProvider(providerKey);
            renewal.setProviderPaymentId(event.providerPaymentId());
            renewal.setProviderSubscriptionId(subscription.getProviderSubscriptionId());
            renewal.setAmountMinor(event.amountMinor() != null ? event.amountMinor()
                    : planRepository.findByPlanKey(planKey)
                            .map(SubscriptionPlan::getAmountMinor).orElse(0L));
            renewal.setCurrency(!blank(event.currency()) ? event.currency() : "INR");
            renewal.setStatus(TransactionStatus.PAID);
            renewal.setPurpose(BillingPurpose.SUBSCRIPTION);
            renewal.setTemplateKey(event.templateKey());
            renewal.setPlanKey(planKey);
            renewal.setIdempotencyKey("webhook:" + providerKey + ":" + event.eventId());
            renewal.setWebhookRef(event.eventId());
            transactionRepository.save(renewal);
            transaction = renewal;
        }

        Entitlement entitlement = entitlementRepository
                .findByUserIdAndSourceAndStatus(userId, EntitlementSource.SUBSCRIPTION,
                        EntitlementStatus.ACTIVE)
                .stream().filter(e -> e.getTemplateKey() == null)
                .findFirst().orElseGet(Entitlement::new);
        boolean isNew = entitlement.getId() == null;
        entitlement.setUserId(userId);
        entitlement.setTemplateKey(null);
        entitlement.setSource(EntitlementSource.SUBSCRIPTION);
        entitlement.setStatus(EntitlementStatus.ACTIVE);
        if (isNew) {
            entitlement.setGrantedAt(now);
        }
        entitlement.setExpiresAt(periodEnd);
        entitlement.setTransactionId(transaction.getId());
        entitlement = entitlementRepository.save(entitlement);
        audit(principal, isNew ? "ENTITLEMENT_GRANTED" : "ENTITLEMENT_EXTENDED",
                "Entitlement", entitlement.getId().toString(), null,
                "plan=" + planKey + " source=SUBSCRIPTION expiresAt=" + periodEnd, userId);
        reconcilePortfolios(userId); // re-upgrade unlocks portfolios
        return true;
    }

    private void expireSubscriptionEntitlements(UUID userId, String principal) {
        for (Entitlement entitlement : entitlementRepository.findByUserIdAndSourceAndStatus(
                userId, EntitlementSource.SUBSCRIPTION, EntitlementStatus.ACTIVE)) {
            entitlement.setStatus(EntitlementStatus.EXPIRED);
            entitlementRepository.save(entitlement);
            audit(principal, "ENTITLEMENT_EXPIRED", "Entitlement",
                    entitlement.getId().toString(), "ACTIVE",
                    "source=SUBSCRIPTION status=EXPIRED", userId);
        }
    }

    // ---------------------------------------------------------------
    // Coupons
    // ---------------------------------------------------------------

    /** Discount math + validation. Percent floors; result floors at 0. */
    static long applyCoupon(long amountMinor, Coupon coupon, String currency, Instant now) {
        if (!coupon.isActive()) {
            throw new BillingException(HttpStatus.BAD_REQUEST, "COUPON_INVALID",
                    "Coupon code is not valid.");
        }
        if (coupon.getExpiresAt() != null && !coupon.getExpiresAt().isAfter(now)) {
            throw new BillingException(HttpStatus.BAD_REQUEST, "COUPON_EXPIRED",
                    "This coupon has expired.");
        }
        if (coupon.getMaxRedemptions() != null
                && coupon.getRedeemedCount() >= coupon.getMaxRedemptions()) {
            throw new BillingException(HttpStatus.BAD_REQUEST, "COUPON_EXHAUSTED",
                    "This coupon has reached its redemption limit.");
        }
        if (!blank(coupon.getCurrency())
                && !coupon.getCurrency().equalsIgnoreCase(currency)) {
            throw new BillingException(HttpStatus.BAD_REQUEST, "COUPON_CURRENCY_MISMATCH",
                    "This coupon does not apply to " + currency + " prices.");
        }
        boolean hasPercent = coupon.getPercentOff() != null;
        boolean hasAmount = coupon.getAmountOffMinor() != null;
        if (hasPercent == hasAmount) {
            throw new BillingException(HttpStatus.BAD_REQUEST, "COUPON_INVALID",
                    "Coupon is misconfigured.");
        }
        long discount = hasPercent
                ? amountMinor * coupon.getPercentOff() / 100
                : coupon.getAmountOffMinor();
        return Math.max(0L, amountMinor - discount);
    }

    // ---------------------------------------------------------------
    // Super-admin
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<AdminTransactionDto> adminTransactions() {
        return transactionRepository.findTop100ByOrderByCreatedAtDesc().stream()
                .map(t -> new AdminTransactionDto(t.getId(), t.getUserId(), t.getProvider(),
                        t.getProviderOrderId(), t.getProviderPaymentId(), t.getAmountMinor(),
                        t.getCurrency(), t.getStatus().name(), t.getPurpose().name(),
                        t.getTemplateKey(), t.getPlanKey(), t.getCouponCode(),
                        t.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminSubscriptionDto> adminSubscriptions() {
        return subscriptionRepository.findTop100ByOrderByCreatedAtDesc().stream()
                .map(s -> new AdminSubscriptionDto(s.getId(), s.getUserId(), s.getPlanKey(),
                        s.getProvider(), s.getProviderSubscriptionId(), s.getStatus().name(),
                        s.getCurrentPeriodStart(), s.getCurrentPeriodEnd(),
                        s.isCancelAtPeriodEnd(), s.getCreatedAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AdminEntitlementDto> adminEntitlements() {
        return entitlementRepository.findTop100ByOrderByGrantedAtDesc().stream()
                .map(BillingService::toAdminDto).toList();
    }

    public AdminEntitlementDto grantEntitlement(String principal,
                                               GrantEntitlementRequest request) {
        if (request == null || request.userId() == null || blank(request.templateKey())) {
            throw new BadRequestException("userId and templateKey are required.");
        }
        userRepository.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Template template = templateRepository.findByKey(request.templateKey().trim())
                .orElseThrow(() -> new ResourceNotFoundException("Template not found"));
        if (request.expiresAt() != null && !request.expiresAt().isAfter(Instant.now())) {
            throw new BadRequestException("expiresAt must be in the future.");
        }
        Entitlement entitlement = new Entitlement();
        entitlement.setUserId(request.userId());
        entitlement.setTemplateKey(template.getKey());
        entitlement.setSource(EntitlementSource.ADMIN_GRANT);
        entitlement.setStatus(EntitlementStatus.ACTIVE);
        entitlement.setGrantedAt(Instant.now());
        entitlement.setExpiresAt(request.expiresAt());
        entitlement = entitlementRepository.save(entitlement);
        audit(principal, "ENTITLEMENT_GRANTED_ADMIN", "Entitlement",
                entitlement.getId().toString(), null,
                "template=" + template.getKey() + " source=ADMIN_GRANT expiresAt="
                        + request.expiresAt(), request.userId());
        return toAdminDto(entitlement);
    }

    public AdminEntitlementDto revokeEntitlement(String principal, UUID entitlementId) {
        Entitlement entitlement = entitlementRepository.findById(entitlementId)
                .orElseThrow(() -> new ResourceNotFoundException("Entitlement not found"));
        if (entitlement.getStatus() != EntitlementStatus.REVOKED) {
            String old = entitlement.getStatus().name();
            entitlement.setStatus(EntitlementStatus.REVOKED);
            entitlement = entitlementRepository.save(entitlement);
            audit(principal, "ENTITLEMENT_REVOKED_ADMIN", "Entitlement",
                    entitlement.getId().toString(), old,
                    "template=" + entitlement.getTemplateKey() + " status=REVOKED",
                    entitlement.getUserId());
        }
        reconcilePortfolios(entitlement.getUserId());
        return toAdminDto(entitlement);
    }

    @Transactional(readOnly = true)
    public List<CouponDto> adminCoupons() {
        return couponRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(BillingService::toDto).toList();
    }

    public CouponDto createCoupon(String principal, CouponRequest request) {
        if (request == null || blank(request.code())) {
            throw new BadRequestException("code is required.");
        }
        String code = request.code().trim().toUpperCase();
        if (!COUPON_CODE.matcher(code).matches()) {
            throw new BadRequestException(
                    "code must be 3-50 chars of A-Z, 0-9, '-' or '_'.");
        }
        if (couponRepository.existsByCodeIgnoreCase(code)) {
            throw new BillingException(HttpStatus.CONFLICT, "COUPON_EXISTS",
                    "A coupon with code '" + code + "' already exists.");
        }
        Coupon coupon = new Coupon();
        coupon.setCode(code);
        applyCouponFields(coupon, request, true);
        coupon = couponRepository.save(coupon);
        audit(principal, "COUPON_CREATE", "Coupon", code, null, summarize(coupon), null);
        return toDto(coupon);
    }

    public CouponDto updateCoupon(String principal, UUID couponId, CouponRequest request) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found"));
        if (request == null) {
            throw new BadRequestException("Coupon details are required.");
        }
        if (!blank(request.code())
                && !request.code().trim().equalsIgnoreCase(coupon.getCode())) {
            throw new BadRequestException("Coupon code is immutable.");
        }
        String old = summarize(coupon);
        applyCouponFields(coupon, request, false);
        coupon = couponRepository.save(coupon);
        audit(principal, "COUPON_UPDATE", "Coupon", coupon.getCode(), old,
                summarize(coupon), null);
        return toDto(coupon);
    }

    /** Soft delete: deactivates so redemption history stays meaningful. */
    public CouponDto deleteCoupon(String principal, UUID couponId) {
        Coupon coupon = couponRepository.findById(couponId)
                .orElseThrow(() -> new ResourceNotFoundException("Coupon not found"));
        String old = summarize(coupon);
        coupon.setActive(false);
        coupon = couponRepository.save(coupon);
        audit(principal, "COUPON_DEACTIVATE", "Coupon", coupon.getCode(), old,
                summarize(coupon), null);
        return toDto(coupon);
    }

    private void applyCouponFields(Coupon coupon, CouponRequest request, boolean create) {
        if (request.percentOff() != null) coupon.setPercentOff(request.percentOff());
        if (request.amountOffMinor() != null) coupon.setAmountOffMinor(request.amountOffMinor());
        // Switching discount kind: setting one clears the other.
        if (request.percentOff() != null && request.amountOffMinor() == null) {
            coupon.setAmountOffMinor(null);
        }
        if (request.amountOffMinor() != null && request.percentOff() == null) {
            coupon.setPercentOff(null);
        }
        boolean hasPercent = coupon.getPercentOff() != null;
        boolean hasAmount = coupon.getAmountOffMinor() != null;
        if (hasPercent == hasAmount) {
            throw new BadRequestException(
                    "Provide exactly one of percentOff or amountOffMinor.");
        }
        if (hasPercent && (coupon.getPercentOff() < 1 || coupon.getPercentOff() > 100)) {
            throw new BadRequestException("percentOff must be between 1 and 100.");
        }
        if (hasAmount && coupon.getAmountOffMinor() <= 0) {
            throw new BadRequestException("amountOffMinor must be greater than zero.");
        }
        if (request.currency() != null) {
            String currency = request.currency().trim().toUpperCase();
            if (!currency.isEmpty() && !CURRENCY.matcher(currency).matches()) {
                throw new BadRequestException("currency must be a 3-letter code (e.g. INR).");
            }
            coupon.setCurrency(currency.isEmpty() ? null : currency);
        }
        if (request.maxRedemptions() != null) {
            if (request.maxRedemptions() < 1) {
                throw new BadRequestException("maxRedemptions must be at least 1.");
            }
            coupon.setMaxRedemptions(request.maxRedemptions());
        }
        if (request.expiresAt() != null) {
            coupon.setExpiresAt(request.expiresAt());
        }
        if (request.active() != null) {
            coupon.setActive(request.active());
        } else if (create) {
            coupon.setActive(true);
        }
    }

    private static String summarize(Coupon coupon) {
        return "code=" + coupon.getCode()
                + " percentOff=" + coupon.getPercentOff()
                + " amountOffMinor=" + coupon.getAmountOffMinor()
                + " currency=" + coupon.getCurrency()
                + " maxRedemptions=" + coupon.getMaxRedemptions()
                + " redeemedCount=" + coupon.getRedeemedCount()
                + " expiresAt=" + coupon.getExpiresAt()
                + " active=" + coupon.isActive();
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    private Template requirePublishedTemplate(String key) {
        Template template = templateRepository.findByKey(key).orElse(null);
        if (template == null || template.getStatus() != TemplateStatus.PUBLISHED) {
            throw new ResourceNotFoundException("Template not found");
        }
        return template;
    }

    /** Major units (₹499.00) -> minor units (49900 paise). */
    static long majorToMinor(BigDecimal major) {
        return major.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private void audit(String principal, String action, String entityName,
                       String entityId, String oldState, String newState, UUID ownerId) {
        AuditLog logEntry = new AuditLog();
        logEntry.setPrincipal(principal);
        logEntry.setAction(action);
        logEntry.setEntityName(entityName);
        logEntry.setEntityId(entityId);
        logEntry.setOldState(oldState);
        logEntry.setNewState(newState);
        logEntry.setOwnerId(ownerId);
        auditLogRepository.save(logEntry);
    }

    private static EntitlementDto toDto(Entitlement e, Instant now) {
        String status = e.getStatus() == EntitlementStatus.ACTIVE
                && e.getExpiresAt() != null && !e.getExpiresAt().isAfter(now)
                ? EntitlementStatus.EXPIRED.name() : e.getStatus().name();
        return new EntitlementDto(e.getId(), e.getTemplateKey(), e.getSource().name(),
                status, e.getGrantedAt(), e.getExpiresAt());
    }

    private static SubscriptionDto toDto(Subscription s) {
        return new SubscriptionDto(s.getPlanKey(), s.getStatus().name(),
                s.getCurrentPeriodEnd(), s.isCancelAtPeriodEnd());
    }

    private static TransactionDto toDto(BillingTransaction t) {
        return new TransactionDto(t.getId(), t.getPurpose().name(), t.getTemplateKey(),
                t.getPlanKey(), t.getAmountMinor(), t.getCurrency(), t.getStatus().name(),
                t.getProvider(), t.getCreatedAt());
    }

    private static AdminEntitlementDto toAdminDto(Entitlement e) {
        return new AdminEntitlementDto(e.getId(), e.getUserId(), e.getTemplateKey(),
                e.getSource().name(), e.getStatus().name(), e.getGrantedAt(),
                e.getExpiresAt(), e.getTransactionId());
    }

    private static CouponDto toDto(Coupon c) {
        return new CouponDto(c.getId(), c.getCode(), c.getPercentOff(),
                c.getAmountOffMinor(), c.getCurrency(), c.getMaxRedemptions(),
                c.getRedeemedCount(), c.getExpiresAt(), c.isActive(), c.getCreatedAt());
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
