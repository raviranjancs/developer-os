package com.raviranjan.os.domain.entity;

import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationRole;
import jakarta.persistence.*;
import java.util.UUID;

/** VEYRA Phase 2: one user's membership of one organization, with role.
 *  createdAt (BaseEntity) is the join time. */
@Entity
@Table(name = "organization_members",
        uniqueConstraints = @UniqueConstraint(name = "ux_org_member_pair",
                columnNames = {"organization_id", "user_id"}))
public class OrganizationMember extends BaseEntity {

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrganizationRole role;

    public UUID getOrganizationId() { return organizationId; }
    public void setOrganizationId(UUID organizationId) { this.organizationId = organizationId; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }
    public OrganizationRole getRole() { return role; }
    public void setRole(OrganizationRole role) { this.role = role; }
}
