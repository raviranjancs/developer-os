package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Template;

import java.util.UUID;

/**
 * Whether a user may select/publish a template (Phase 5 gate).
 *
 * <p>Phase 6 (billing) backs this with one-time purchases (permanent)
 * and subscriptions (while active), granted only from server-verified
 * payment webhooks or audited super-admin grants. Entitlement is never
 * derived from client input. See docs/BILLING.md.
 */
public interface TemplateEntitlementService {

    boolean isEntitled(UUID userId, Template template);

    /** Premium plan active (Phase 11 multi-portfolio gate). */
    default boolean isPremium(UUID userId) { return false; }

    /** Portfolio limit for the plan; central rule in EntitlementService. */
    default int portfolioLimit(UUID userId) {
        return isPremium(userId)
                ? EntitlementService.PREMIUM_PORTFOLIO_LIMIT
                : EntitlementService.FREE_PORTFOLIO_LIMIT;
    }
}
