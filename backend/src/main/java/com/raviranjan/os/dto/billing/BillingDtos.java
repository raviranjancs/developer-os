package com.raviranjan.os.dto.billing;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Billing DTOs (Phase 6). Field names are the frontend contract:
 * checkout {@code {transactionId, provider, sandbox, amountMinor,
 * currency, status, checkout:{providerOrderId, keyId?, checkoutUrl?,
 * simulateUrl?}}} and overview {@code {providerConfigured, provider,
 * sandbox, entitlements[], subscription|null, transactions[]}}.
 * Secrets and raw provider payloads are never exposed.
 */
public final class BillingDtos {

    private BillingDtos() {}

    /**
     * Checkout body: exactly one of templateKey / planKey. Any
     * client-sent amount is ignored — price is computed server-side
     * from the template/plan row.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CheckoutRequest(
            String templateKey,
            String planKey,
            String couponCode,
            Long amountMinor
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CheckoutResponse(
            UUID transactionId,
            String provider,
            boolean sandbox,
            long amountMinor,
            String currency,
            String status,
            Map<String, Object> checkout
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record EntitlementDto(
            UUID id,
            String templateKey,
            String source,
            String status,
            Instant grantedAt,
            Instant expiresAt
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SubscriptionDto(
            String planKey,
            String status,
            Instant currentPeriodEnd,
            boolean cancelAtPeriodEnd
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record TransactionDto(
            UUID id,
            String purpose,
            String templateKey,
            String planKey,
            long amountMinor,
            String currency,
            String status,
            String provider,
            Instant createdAt
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record BillingOverviewDto(
            boolean providerConfigured,
            String provider,
            boolean sandbox,
            List<EntitlementDto> entitlements,
            SubscriptionDto subscription,
            List<TransactionDto> transactions
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SimulateRequest(UUID transactionId) {}

    // ---------------------------------------------------------------
    // Super-admin
    // ---------------------------------------------------------------

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AdminTransactionDto(
            UUID id, UUID userId, String provider, String providerOrderId,
            String providerPaymentId, long amountMinor, String currency,
            String status, String purpose, String templateKey, String planKey,
            String couponCode, Instant createdAt
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AdminSubscriptionDto(
            UUID id, UUID userId, String planKey, String provider,
            String providerSubscriptionId, String status,
            Instant currentPeriodStart, Instant currentPeriodEnd,
            boolean cancelAtPeriodEnd, Instant createdAt
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AdminEntitlementDto(
            UUID id, UUID userId, String templateKey, String source,
            String status, Instant grantedAt, Instant expiresAt,
            UUID transactionId
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GrantEntitlementRequest(
            UUID userId, String templateKey, Instant expiresAt
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CouponDto(
            UUID id, String code, Integer percentOff, Long amountOffMinor,
            String currency, Integer maxRedemptions, int redeemedCount,
            Instant expiresAt, boolean active, Instant createdAt
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CouponRequest(
            String code, Integer percentOff, Long amountOffMinor,
            String currency, Integer maxRedemptions, Instant expiresAt,
            Boolean active
    ) {}
}
