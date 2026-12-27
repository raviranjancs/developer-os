package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.BillingEnums.BillingPurpose;
import com.raviranjan.os.domain.enums.BillingEnums.TransactionStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * One checkout/payment attempt (Phase 6), table {@code transactions}.
 * Amount is always computed server-side from the template/plan price and
 * stored in minor units (paise/cents). Status moves CREATED -> PAID only
 * from a signature-verified webhook.
 */
@Entity
@Table(name = "transactions")
public class BillingTransaction extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_order_id", length = 200)
    private String providerOrderId;

    @Column(name = "provider_payment_id", length = 200)
    private String providerPaymentId;

    @Column(name = "provider_subscription_id", length = 200)
    private String providerSubscriptionId;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status = TransactionStatus.CREATED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private BillingPurpose purpose;

    @Column(name = "template_key", length = 100)
    private String templateKey;

    @Column(name = "plan_key", length = 100)
    private String planKey;

    @Column(name = "coupon_code", length = 50)
    private String couponCode;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 200)
    private String idempotencyKey;

    /** Provider webhook event id that last transitioned this transaction. */
    @Column(name = "webhook_ref", length = 200)
    private String webhookRef;

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getProviderOrderId() { return providerOrderId; }
    public void setProviderOrderId(String providerOrderId) { this.providerOrderId = providerOrderId; }
    public String getProviderPaymentId() { return providerPaymentId; }
    public void setProviderPaymentId(String providerPaymentId) { this.providerPaymentId = providerPaymentId; }
    public String getProviderSubscriptionId() { return providerSubscriptionId; }
    public void setProviderSubscriptionId(String providerSubscriptionId) { this.providerSubscriptionId = providerSubscriptionId; }
    public long getAmountMinor() { return amountMinor; }
    public void setAmountMinor(long amountMinor) { this.amountMinor = amountMinor; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public TransactionStatus getStatus() { return status; }
    public void setStatus(TransactionStatus status) { this.status = status; }
    public BillingPurpose getPurpose() { return purpose; }
    public void setPurpose(BillingPurpose purpose) { this.purpose = purpose; }
    public String getTemplateKey() { return templateKey; }
    public void setTemplateKey(String templateKey) { this.templateKey = templateKey; }
    public String getPlanKey() { return planKey; }
    public void setPlanKey(String planKey) { this.planKey = planKey; }
    public String getCouponCode() { return couponCode; }
    public void setCouponCode(String couponCode) { this.couponCode = couponCode; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public void setIdempotencyKey(String idempotencyKey) { this.idempotencyKey = idempotencyKey; }
    public String getWebhookRef() { return webhookRef; }
    public void setWebhookRef(String webhookRef) { this.webhookRef = webhookRef; }
}
