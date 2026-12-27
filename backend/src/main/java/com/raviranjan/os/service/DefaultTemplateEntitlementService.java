package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementStatus;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import com.raviranjan.os.repository.EntitlementRepository;
import com.raviranjan.os.repository.SubscriptionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Phase 6 entitlement rule, replacing the Phase 5 stub:
 * <ul>
 *   <li>FREE template: entitled for everyone.</li>
 *   <li>ACTIVE entitlement row for the template (permanent, or
 *       expiresAt in the future) — one-time purchase or admin grant.</li>
 *   <li>SUBSCRIPTION-priced template + a subscription granting access
 *       (ACTIVE with period end in the future, or CANCELLED with
 *       cancelAtPeriodEnd until the period ends).</li>
 * </ul>
 * Rows are created only by verified payment webhooks or super-admin
 * grants. Expiry blocks select/publish (existing Phase 5 gate); an
 * already-published snapshot is never touched by entitlement changes.
 */
@Service
public class DefaultTemplateEntitlementService implements TemplateEntitlementService {

    private final EntitlementRepository entitlementRepository;
    private final SubscriptionRepository subscriptionRepository;

    public DefaultTemplateEntitlementService(EntitlementRepository entitlementRepository,
                                             SubscriptionRepository subscriptionRepository) {
        this.entitlementRepository = entitlementRepository;
        this.subscriptionRepository = subscriptionRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isEntitled(UUID userId, Template template) {
        if (template == null) {
            return false;
        }
        if (template.getPricingType() == TemplatePricingType.FREE) {
            return true;
        }
        if (userId == null) {
            return false;
        }
        Instant now = Instant.now();
        boolean hasEntitlement = entitlementRepository
                .findByUserIdAndTemplateKeyAndStatus(
                        userId, template.getKey(), EntitlementStatus.ACTIVE)
                .stream().anyMatch(e -> e.isCurrentlyActive(now));
        if (hasEntitlement) {
            return true;
        }
        if (template.getPricingType() == TemplatePricingType.SUBSCRIPTION) {
            return subscriptionRepository.findByUserIdOrderByCreatedAtDesc(userId)
                    .stream().anyMatch(s -> s.grantsAccess(now));
        }
        return false;
    }

    /** Premium = subscription granting access now (pro plan). */
    @Override
    @Transactional(readOnly = true)
    public boolean isPremium(UUID userId) {
        if (userId == null) return false;
        Instant now = Instant.now();
        return subscriptionRepository.findByUserIdOrderByCreatedAtDesc(userId)
                .stream().anyMatch(s -> s.grantsAccess(now));
    }
}
