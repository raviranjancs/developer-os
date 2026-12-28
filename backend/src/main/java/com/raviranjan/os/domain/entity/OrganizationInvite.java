package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationInviteStatus;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationRole;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/**
 * VEYRA Phase 2 organization invite, addressed to an existing user
 * (resolved by username or email at creation). Only the SHA-256 hash of
 * the invite token is stored; the raw token is returned once, in the
 * create response, for the inviter to share as a link. Accepting (by id
 * or by token) additionally requires being logged in as the invited
 * user, so a forwarded link alone cannot join someone else.
 */
@Entity
@Table(name = "organization_invites",
        uniqueConstraints = @UniqueConstraint(name = "ux_org_invite_token_hash",
                columnNames = "token_hash"))
public class OrganizationInvite extends BaseEntity {

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "invited_user_id", nullable = false)
    private UUID invitedUserId;

    @Column(name = "invited_by_id", nullable = false)
    private UUID invitedById;

    /** Role granted on accept. Never OWNER (use transfer-ownership). */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrganizationRole role;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrganizationInviteStatus status = OrganizationInviteStatus.PENDING;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "responded_at")
    private Instant respondedAt;

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getInvitedUserId() { return invitedUserId; }
    public void setInvitedUserId(UUID invitedUserId) { this.invitedUserId = invitedUserId; }
    public UUID getInvitedById() { return invitedById; }
    public void setInvitedById(UUID invitedById) { this.invitedById = invitedById; }
    public OrganizationRole getRole() { return role; }
    public void setRole(OrganizationRole role) { this.role = role; }
    public OrganizationInviteStatus getStatus() { return status; }
    public void setStatus(OrganizationInviteStatus status) { this.status = status; }
    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getRespondedAt() { return respondedAt; }
    public void setRespondedAt(Instant respondedAt) { this.respondedAt = respondedAt; }
}
