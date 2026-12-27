package com.raviranjan.os.domain.enums;

/** Billing enums (Phase 6). Stored as strings; values are API-stable. */
public final class BillingEnums {
    private BillingEnums() {}

    public enum EntitlementSource { ONE_TIME_PURCHASE, SUBSCRIPTION, ADMIN_GRANT }
    public enum EntitlementStatus { ACTIVE, REVOKED, EXPIRED }
    public enum TransactionStatus { CREATED, PAID, FAILED, REFUNDED }
    public enum BillingPurpose { TEMPLATE_PURCHASE, SUBSCRIPTION }
    public enum SubscriptionStatus { ACTIVE, PAST_DUE, CANCELLED, EXPIRED }
    public enum PlanInterval { MONTH }
    public enum WebhookEventStatus { PROCESSED, IGNORED, FAILED }
}
