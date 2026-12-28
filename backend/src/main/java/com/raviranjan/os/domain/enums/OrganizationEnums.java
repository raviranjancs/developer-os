package com.raviranjan.os.domain.enums;

/** VEYRA Phase 2 organization enums. Stored as strings. */
public final class OrganizationEnums {
    private OrganizationEnums() {}

    /**
     * Membership role, most to least privileged. Permission matrix is
     * enforced in OrganizationService:
     * OWNER  - everything, incl. delete, ownership transfer, owner roles
     * ADMIN  - edit profile/slug/visibility, invite/revoke, manage
     *          members below ADMIN (cannot grant ADMIN/OWNER)
     * EDITOR - edit profile content (not slug/visibility), read members
     * MEMBER - read org + members
     * VIEWER - read org + members
     */
    public enum OrganizationRole {
        OWNER(5), ADMIN(4), EDITOR(3), MEMBER(2), VIEWER(1);
        private final int rank;
        OrganizationRole(int rank) { this.rank = rank; }
        public int rank() { return rank; }
        public boolean atLeast(OrganizationRole other) { return rank >= other.rank; }
    }

    /** PUBLIC orgs serve GET /api/v1/public/org/{slug}; PRIVATE orgs are
     *  members-only and indistinguishable from missing for everyone else. */
    public enum OrganizationVisibility { PUBLIC, PRIVATE }

    public enum OrganizationInviteStatus { PENDING, ACCEPTED, DECLINED, REVOKED, EXPIRED }
}
