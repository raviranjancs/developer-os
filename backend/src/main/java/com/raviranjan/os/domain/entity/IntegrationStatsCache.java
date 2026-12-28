package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.ProviderType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.UUID;

/**
 * Phase 23 owner-scoped cache of one user's public coding-platform
 * stats (GitHub / LeetCode / GFG). One row per (owner, provider);
 * {@code payload} is the provider JSON exactly as served by
 * {@code GET /api/v1/public/u/{username}/activity} (minus the
 * serve-time {@code stale}/{@code fetchedAt} annotations).
 *
 * <p>Unlike the legacy platform-singleton sync tables
 * (github_repositories, leetcode/gfg profiles), every row belongs to
 * exactly one Shilp user, so one user's sync can never overwrite or
 * leak another user's stats. Created by ddl-auto; see also
 * V19__phase23_integration_stats_cache.sql for manual/Flyway setups.
 */
@Entity
@Table(name = "integration_stats_cache",
        uniqueConstraints = @UniqueConstraint(
                name = "ux_integration_stats_cache_owner_provider",
                columnNames = {"owner_id", "provider"}))
public class IntegrationStatsCache extends BaseEntity {

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private ProviderType provider;

    /** Platform username the payload was fetched for. */
    @Column(nullable = false, length = 150)
    private String username;

    /** Provider stats JSON (TEXT). */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    public UUID getOwnerId() { return ownerId; }
    public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
    public ProviderType getProvider() { return provider; }
    public void setProvider(ProviderType provider) { this.provider = provider; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }
    public Instant getFetchedAt() { return fetchedAt; }
    public void setFetchedAt(Instant fetchedAt) { this.fetchedAt = fetchedAt; }
}
