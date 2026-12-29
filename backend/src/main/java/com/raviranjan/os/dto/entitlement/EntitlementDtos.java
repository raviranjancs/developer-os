package com.raviranjan.os.dto.entitlement;

import java.time.Instant;
import java.util.List;

/** VEYRA Phase 5 GET /api/v1/me/entitlements payload. */
public final class EntitlementDtos {
    private EntitlementDtos() {}

    public record LimitsDto(int portfolios, long aiDaily, long aiMonthly,
                            int orgMembers, int businessProducts) {}

    public record UsageDto(long portfolios, long portfoliosRemaining) {}

    public record FeatureDto(String key, boolean enabled) {}

    public record TemplateEntitlementDto(String templateKey, String source,
                                         Instant expiresAt) {}

    public record SubscriptionSummaryDto(String planKey, String status,
                                         Instant currentPeriodEnd,
                                         boolean cancelAtPeriodEnd) {}

    /**
     * Central entitlement snapshot, computed server-side from the
     * subscription + entitlement rows only (never client input).
     * {@code plan} is PREMIUM when a subscription currently grants
     * access, otherwise FREE.
     */
    public record MeEntitlementsDto(String plan, boolean premium,
                                    LimitsDto limits, UsageDto usage,
                                    List<FeatureDto> features,
                                    List<TemplateEntitlementDto> templateEntitlements,
                                    SubscriptionSummaryDto subscription) {}
}
