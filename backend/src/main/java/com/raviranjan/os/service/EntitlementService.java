package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Entitlement;
import com.raviranjan.os.domain.entity.Subscription;
import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementStatus;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import com.raviranjan.os.dto.entitlement.EntitlementDtos.FeatureDto;
import com.raviranjan.os.dto.entitlement.EntitlementDtos.LimitsDto;
import com.raviranjan.os.dto.entitlement.EntitlementDtos.MeEntitlementsDto;
import com.raviranjan.os.dto.entitlement.EntitlementDtos.SubscriptionSummaryDto;
import com.raviranjan.os.dto.entitlement.EntitlementDtos.TemplateEntitlementDto;
import com.raviranjan.os.dto.entitlement.EntitlementDtos.UsageDto;
import com.raviranjan.os.repository.EntitlementRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.SubscriptionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * VEYRA Phase 5 central entitlement rules — the single place that
 * decides premium, template entitlement and plan limits.
 *
 * <p>Previously this logic was split: DefaultTemplateEntitlementService
 * (template/premium), PortfolioService + PortfolioScopeService (the
 * 1-vs-5 portfolio limit, duplicated constants) and AiStudioService
 * (its own isPro). Those now delegate here; the portfolio limit lives
 * only in {@link #FREE_PORTFOLIO_LIMIT}/{@link #PREMIUM_PORTFOLIO_LIMIT}.
 *
 * <p>Rules (unchanged from Phase 6/11):
 * <ul>
 *   <li>Premium = a subscription currently granting access (ACTIVE
 *       with period end in the future, or CANCELLED with
 *       cancelAtPeriodEnd until the period ends).</li>
 *   <li>FREE template: entitled for everyone. Otherwise an ACTIVE,
 *       unexpired entitlement row for the template, or a
 *       SUBSCRIPTION-priced template while premium.</li>
 *   <li>Portfolios: free 1, premium 5 (non-deleted rows).</li>
 * </ul>
 * Entitlement is derived only from server-side rows granted by
 * verified webhooks / super-admin grants — never client input.
 */
@Service
public class EntitlementService {

    public static final int FREE_PORTFOLIO_LIMIT = 1;
    public static final int PREMIUM_PORTFOLIO_LIMIT = 5;

    // Social Phase E (owner decision 2026-12-29): text posts are
    // always free and unlimited (safety rate caps still apply);
    // GIF posts are Premium; image upload is Coming Soon for
    // everyone. Remaining caps decided here, documented in
    // docs/VEYRA_SOCIAL_E.md.
    public static final int FREE_ORG_MEMBER_LIMIT = 5;
    public static final int PREMIUM_ORG_MEMBER_LIMIT = 50;
    public static final int FREE_BUSINESS_PRODUCT_LIMIT = 10;
    public static final int PREMIUM_BUSINESS_PRODUCT_LIMIT = 100;

    private final EntitlementRepository entitlementRepository;
    private final SubscriptionRepository subscriptionRepository;
    /** Null in legacy unit-test wiring (usage count then reports 0). */
    private final PortfolioRepository portfolioRepository;

    // AI limits mirror AiStudioService's app.ai.* config so the
    // entitlements snapshot reports the same numbers the AI gate uses.
    @Value("${app.ai.free-daily-limit:10}")
    private long aiFreeDaily = 10;
    @Value("${app.ai.free-monthly-limit:100}")
    private long aiFreeMonthly = 100;
    @Value("${app.ai.pro-daily-limit:100}")
    private long aiProDaily = 100;
    @Value("${app.ai.pro-monthly-limit:1000}")
    private long aiProMonthly = 1000;

    @Autowired
    public EntitlementService(EntitlementRepository entitlementRepository,
                              SubscriptionRepository subscriptionRepository,
                              PortfolioRepository portfolioRepository) {
        this.entitlementRepository = entitlementRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.portfolioRepository = portfolioRepository;
    }

    /** Legacy wiring (DefaultTemplateEntitlementService adapter/tests). */
    public EntitlementService(EntitlementRepository entitlementRepository,
                              SubscriptionRepository subscriptionRepository) {
        this(entitlementRepository, subscriptionRepository, null);
    }

    @Transactional(readOnly = true)
    public boolean isPremium(UUID userId) {
        if (userId == null) return false;
        Instant now = Instant.now();
        return subscriptionRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream().anyMatch(s -> s.grantsAccess(now));
    }

    @Transactional(readOnly = true)
    public boolean isEntitled(UUID userId, Template template) {
        if (template == null) return false;
        if (template.getPricingType() == TemplatePricingType.FREE) return true;
        if (userId == null) return false;
        Instant now = Instant.now();
        boolean hasEntitlement = entitlementRepository
                .findByUserIdAndTemplateKeyAndStatus(
                        userId, template.getKey(), EntitlementStatus.ACTIVE)
                .stream().anyMatch(e -> e.isCurrentlyActive(now));
        if (hasEntitlement) return true;
        return template.getPricingType() == TemplatePricingType.SUBSCRIPTION
                && isPremium(userId);
    }

    /** The one portfolio-limit rule (free 1 / premium 5). */
    @Transactional(readOnly = true)
    public int portfolioLimit(UUID userId) {
        return isPremium(userId) ? PREMIUM_PORTFOLIO_LIMIT : FREE_PORTFOLIO_LIMIT;
    }

    public int portfolioLimitForPremium(boolean premium) {
        return premium ? PREMIUM_PORTFOLIO_LIMIT : FREE_PORTFOLIO_LIMIT;
    }

    /** Members per organization, by the organization owner's plan. */
    @Transactional(readOnly = true)
    public int orgMemberLimit(UUID ownerId) {
        return isPremium(ownerId) ? PREMIUM_ORG_MEMBER_LIMIT : FREE_ORG_MEMBER_LIMIT;
    }

    /** Products per business portfolio, by the owner's plan. */
    @Transactional(readOnly = true)
    public int businessProductLimit(UUID ownerId) {
        return isPremium(ownerId)
                ? PREMIUM_BUSINESS_PRODUCT_LIMIT : FREE_BUSINESS_PRODUCT_LIMIT;
    }

    /** GIF posts are Premium-only; text posts are always free. */
    @Transactional(readOnly = true)
    public boolean canPostGif(UUID userId) {
        return isPremium(userId);
    }

    /** GET /api/v1/me/entitlements snapshot. */
    @Transactional(readOnly = true)
    public MeEntitlementsDto snapshot(UUID userId) {
        Instant now = Instant.now();
        List<Subscription> subscriptions = userId == null ? List.of()
                : subscriptionRepository.findByUserIdOrderByCreatedAtDesc(userId);
        boolean premium = subscriptions.stream().anyMatch(s -> s.grantsAccess(now));
        int portfolioLimit = portfolioLimitForPremium(premium);
        long portfolioCount = portfolioRepository == null || userId == null
                ? 0 : portfolioRepository.countByOwnerIdAndDeletedAtIsNull(userId);
        List<TemplateEntitlementDto> templateEntitlements = userId == null ? List.of()
                : entitlementRepository.findByUserIdOrderByGrantedAtDesc(userId).stream()
                        .filter(e -> e.isCurrentlyActive(now) && e.getTemplateKey() != null)
                        .map(EntitlementService::toDto)
                        .toList();
        SubscriptionSummaryDto subscription = subscriptions.stream()
                .filter(s -> s.grantsAccess(now))
                .findFirst()
                .or(() -> subscriptions.stream().findFirst())
                .map(s -> new SubscriptionSummaryDto(s.getPlanKey(),
                        s.getStatus() != null ? s.getStatus().name() : null,
                        s.getCurrentPeriodEnd(), s.isCancelAtPeriodEnd()))
                .orElse(null);
        return new MeEntitlementsDto(
                premium ? "PREMIUM" : "FREE",
                premium,
                new LimitsDto(portfolioLimit,
                        premium ? aiProDaily : aiFreeDaily,
                        premium ? aiProMonthly : aiFreeMonthly,
                        premium ? PREMIUM_ORG_MEMBER_LIMIT : FREE_ORG_MEMBER_LIMIT,
                        premium ? PREMIUM_BUSINESS_PRODUCT_LIMIT
                                : FREE_BUSINESS_PRODUCT_LIMIT),
                new UsageDto(portfolioCount,
                        Math.max(0, portfolioLimit - portfolioCount)),
                List.of(
                        new FeatureDto("MULTIPLE_PORTFOLIOS", premium),
                        new FeatureDto("GIF_POSTS", premium),
                        // Image upload is Coming Soon for every plan.
                        new FeatureDto("IMAGE_UPLOAD", false),
                        new FeatureDto("SUBSCRIPTION_TEMPLATES", premium),
                        new FeatureDto("PREMIUM_TEMPLATES",
                                premium || !templateEntitlements.isEmpty())),
                templateEntitlements,
                subscription);
    }

    private static TemplateEntitlementDto toDto(Entitlement e) {
        return new TemplateEntitlementDto(e.getTemplateKey(),
                e.getSource() != null ? e.getSource().name() : null,
                e.getExpiresAt());
    }
}
