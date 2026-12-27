package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementSource;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A user's right to use a premium template (Phase 6). Granted ONLY from a
 * signature-verified payment webhook or a super-admin grant — never from
 * client input or a frontend redirect.
 *
 * <p>{@code templateKey} is null for the plan-level subscription
 * entitlement row (source SUBSCRIPTION): subscription templates are
 * entitled via the active {@link Subscription} check in
 * TemplateEntitlementService, and this row records the grant/expiry for
 * display and audit. {@code expiresAt} null = permanent (one-time).
 */
@Entity
@Table(name = "entitlements")
public class Entitlement extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "template_key", length = 100)
    private String templateKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EntitlementSource source;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EntitlementStatus status = EntitlementStatus.ACTIVE;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt = Instant.now();

    /** Null = permanent. */
    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "transaction_id")
    private UUID transactionId;

    public boolean isCurrentlyActive(Instant now) {
        return status == EntitlementStatus.ACTIVE
                && (expiresAt == null || expiresAt.isAfter(now));
    }

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getTemplateKey() { return templateKey; }
    public void setTemplateKey(String templateKey) { this.templateKey = templateKey; }
    public EntitlementSource getSource() { return source; }
    public void setSource(EntitlementSource source) { this.source = source; }
    public EntitlementStatus getStatus() { return status; }
    public void setStatus(EntitlementStatus status) { this.status = status; }
    public Instant getGrantedAt() { return grantedAt; }
    public void setGrantedAt(Instant grantedAt) { this.grantedAt = grantedAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public UUID getTransactionId() { return transactionId; }
    public void setTransactionId(UUID transactionId) { this.transactionId = transactionId; }
}
