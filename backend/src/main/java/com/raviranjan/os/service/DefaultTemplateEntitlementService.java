package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.repository.EntitlementRepository;
import com.raviranjan.os.repository.SubscriptionRepository;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Adapter keeping the Phase 5/6 {@link TemplateEntitlementService}
 * interface (injected into TemplateService/BillingService) while all
 * rules live in the central {@link EntitlementService} (Phase 5).
 * The two-repository constructor is preserved for existing unit tests.
 */
@Service
public class DefaultTemplateEntitlementService implements TemplateEntitlementService {

    private final EntitlementService entitlementService;

    public DefaultTemplateEntitlementService(EntitlementRepository entitlementRepository,
                                             SubscriptionRepository subscriptionRepository) {
        this.entitlementService =
                new EntitlementService(entitlementRepository, subscriptionRepository);
    }

    @Override
    public boolean isEntitled(UUID userId, Template template) {
        return entitlementService.isEntitled(userId, template);
    }

    /** Premium = subscription granting access now (pro plan). */
    @Override
    public boolean isPremium(UUID userId) {
        return entitlementService.isPremium(userId);
    }

    @Override
    public int portfolioLimit(UUID userId) {
        return entitlementService.portfolioLimit(userId);
    }
}
