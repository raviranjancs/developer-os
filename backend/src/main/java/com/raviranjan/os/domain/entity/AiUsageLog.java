package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/**
 * One AI Studio generation attempt (Phase 7), for quota accounting and
 * rate limiting. Deliberately stores NO prompt or response content.
 * Platform quota counts rows with byok=false and status=SUCCESS;
 * BYOK rows are logged for rate limiting/audit but never counted
 * against platform limits.
 */
@Entity
@Table(name = "ai_usage_logs")
public class AiUsageLog extends BaseEntity {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 50)
    private String feature;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(length = 100)
    private String model;

    @Column(name = "approx_tokens", nullable = false)
    private int approxTokens;

    @Column(nullable = false)
    private boolean byok;

    /** SUCCESS or ERROR. */
    @Column(nullable = false, length = 20)
    private String status;

    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public String getFeature() { return feature; }
    public void setFeature(String feature) { this.feature = feature; }
    public String getProvider() { return provider; }
    public void setProvider(String provider) { this.provider = provider; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public int getApproxTokens() { return approxTokens; }
    public void setApproxTokens(int approxTokens) { this.approxTokens = approxTokens; }
    public boolean isByok() { return byok; }
    public void setByok(boolean byok) { this.byok = byok; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
