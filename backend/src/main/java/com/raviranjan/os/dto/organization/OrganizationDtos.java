package com.raviranjan.os.dto.organization;

import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationInviteStatus;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationRole;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationVisibility;
import java.time.Instant;
import java.util.UUID;

/** VEYRA Phase 2 organization DTOs. No owner/user ids beyond usernames
 *  in member/invite views; the caller always comes from the JWT. */
public final class OrganizationDtos {
    private OrganizationDtos() {}

    /** Create: name required; slug optional (derived from name when
     *  blank); visibility optional (default PUBLIC). */
    public record CreateOrganizationRequest(String name, String slug, String description,
            String logoUrl, String coverImageUrl, String websiteUrl, String location,
            String email, OrganizationVisibility visibility) {}

    /** Update (PUT, partial): null = unchanged, blank string clears an
     *  optional field. Slug/visibility changes need ADMIN or OWNER. */
    public record UpdateOrganizationRequest(String name, String slug, String description,
            String logoUrl, String coverImageUrl, String websiteUrl, String location,
            String email, OrganizationVisibility visibility) {}

    /** Member view of an organization (also the list-mine item). */
    public record OrganizationDto(UUID id, String slug, String name, String description,
            String logoUrl, String coverImageUrl, String websiteUrl, String location,
            String email, OrganizationVisibility visibility, OrganizationRole myRole,
            long memberCount, Instant createdAt, Instant updatedAt) {}

    /** Public view: PUBLIC orgs only; no member roster, just the count. */
    public record PublicOrganizationDto(UUID id, String slug, String name, String description,
            String logoUrl, String coverImageUrl, String websiteUrl, String location,
            String email, long memberCount, Instant createdAt, Instant updatedAt) {}

    public record MemberDto(UUID userId, String username, String displayName,
            OrganizationRole role, Instant joinedAt) {}

    public record UpdateMemberRoleRequest(OrganizationRole role) {}

    public record TransferOwnershipRequest(UUID userId) {}

    /** Invite an existing user by username OR email (exactly one).
     *  Role optional (default MEMBER); OWNER is not invitable. */
    public record CreateInviteRequest(String username, String email, OrganizationRole role) {}

    public record InviteDto(UUID id, UUID organizationId, String organizationSlug,
            String organizationName, String invitedUsername, String invitedByUsername,
            OrganizationRole role, OrganizationInviteStatus status,
            Instant expiresAt, Instant createdAt) {}

    /** Create-invite response: the raw token appears only here, once. */
    public record CreatedInviteDto(InviteDto invite, String token) {}

    public record AcceptInviteByTokenRequest(String token) {}
}
