package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.BillingEnums.PlanInterval;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** A purchasable recurring plan (Phase 6). Seeded: pro-monthly ₹199/mo. */
@Entity
@Table(name = "subscription_plans")
public class SubscriptionPlan extends BaseEntity {

    public static final String PRO_MONTHLY = "pro-monthly";

    @Column(name = "plan_key", nullable = false, unique = true, length = 100)
    private String planKey;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "amount_minor", nullable = false)
    private long amountMinor;

    @Column(nullable = false, length = 3)
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PlanInterval interval = PlanInterval.MONTH;

    @Column(nullable = false)
    private boolean active = true;

    public String getPlanKey() { return planKey; }
    public void setPlanKey(String planKey) { this.planKey = planKey; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public long getAmountMinor() { return amountMinor; }
    public void setAmountMinor(long amountMinor) { this.amountMinor = amountMinor; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public PlanInterval getInterval() { return interval; }
    public void setInterval(PlanInterval interval) { this.interval = interval; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
}
