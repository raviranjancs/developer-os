package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;

/** Hashed, expiring token record. The raw token is never stored. */
@Entity
@Table(name = "refresh_tokens")
public class RefreshToken extends BaseEntity {

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    /** Exactly one of userId / adminUserId is set (DB check constraint in V9). */
    @Column(name = "user_id")
    private java.util.UUID userId;

    @Column(name = "admin_user_id")
    private java.util.UUID adminUserId;

    /** Rotation family: reuse of a revoked token revokes the whole family. */
    @Column(name = "family_id", nullable = false)
    private java.util.UUID familyId;

    @Column(name = "replaced_by_id")
    private java.util.UUID replacedById;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "used_at")
    private Instant usedAt;

    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }
    public java.util.UUID getUserId() { return userId; }
    public void setUserId(java.util.UUID userId) { this.userId = userId; }
    public java.util.UUID getAdminUserId() { return adminUserId; }
    public void setAdminUserId(java.util.UUID adminUserId) { this.adminUserId = adminUserId; }
    public java.util.UUID getFamilyId() { return familyId; }
    public void setFamilyId(java.util.UUID familyId) { this.familyId = familyId; }
    public java.util.UUID getReplacedById() { return replacedById; }
    public void setReplacedById(java.util.UUID replacedById) { this.replacedById = replacedById; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }
    public Instant getUsedAt() { return usedAt; }
    public void setUsedAt(Instant usedAt) { this.usedAt = usedAt; }
    public boolean isUsable(Instant now) {
        return revokedAt == null && usedAt == null && expiresAt != null && expiresAt.isAfter(now);
    }
}
