package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Organization;
import com.raviranjan.os.domain.entity.OrganizationInvite;
import com.raviranjan.os.domain.entity.OrganizationMember;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationInviteStatus;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationRole;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationVisibility;
import com.raviranjan.os.dto.organization.OrganizationDtos.*;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.OrganizationException;
import com.raviranjan.os.exception.PlanLimitException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.OrganizationInviteRepository;
import com.raviranjan.os.repository.OrganizationMemberRepository;
import com.raviranjan.os.repository.OrganizationRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * VEYRA Phase 2 organizations: CRUD, memberships with roles, invites.
 *
 * <p>Tenant isolation: the caller id always comes from the JWT (see
 * OrganizationController). A non-member asking for an organization by
 * id gets a plain 404, indistinguishable from a missing one; a member
 * without the needed role gets 403 ORG_FORBIDDEN. PRIVATE organizations
 * are 404 on the public endpoint for everyone, members included (they
 * use the /me endpoint).
 *
 * <p>Permission matrix (see OrganizationRole): OWNER everything incl.
 * delete/transfer/granting OWNER; ADMIN edits profile+slug+visibility,
 * invites/revokes, and manages members below ADMIN (cannot grant
 * ADMIN/OWNER, cannot touch OWNER/ADMIN members); EDITOR edits profile
 * content only; MEMBER/VIEWER read. The sole OWNER cannot leave, be
 * removed, or be demoted — transfer ownership or delete instead.
 *
 * <p>Invites address an existing user by username or email. Only the
 * SHA-256 hash of the token is stored; the raw token is returned once
 * at creation. Accepting by id or token requires being logged in as
 * the invited user. Invites expire after {@link #INVITE_TTL}.
 */
@Service
@Transactional
public class OrganizationService {

    public static final Duration INVITE_TTL = Duration.ofDays(7);
    private static final Pattern SLUG_PATTERN =
            Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Set<String> RESERVED_SLUGS = Set.of(
            "admin", "api", "me", "org", "orgs", "organization", "organizations",
            "public", "u", "b", "dashboard", "login", "signup", "register",
            "settings", "billing", "templates", "workspace", "veyra", "shilp",
            "www", "support", "help", "about", "explore", "feed", "jobs",
            "company", "companies", "new", "edit", "invite", "invites",
            "members", "profile", "search", "notifications", "messages",
            "null", "undefined", "main", "preview", "inbox", "analytics",
            "activity", "contact", "ai", "root", "system", "official");

    private final OrganizationRepository organizations;
    private final OrganizationMemberRepository members;
    private final OrganizationInviteRepository invites;
    private final UserRepository users;
    /** Phase 13 notifications; null in unit tests using the legacy constructor. */
    private final OwnerNotificationService notifications;
    /** Phase E member cap by owner plan; null in legacy tests = free. */
    private EntitlementService entitlements;
    private final SecureRandom random = new SecureRandom();

    @Autowired(required = false)
    public void setEntitlements(EntitlementService entitlements) {
        this.entitlements = entitlements;
    }

    private int memberLimit(Organization org) {
        return entitlements == null
                ? EntitlementService.FREE_ORG_MEMBER_LIMIT
                : entitlements.orgMemberLimit(org.getCreatedById());
    }

    /** Actual members only: pending invites may exceed the cap, but
     *  accepting past it is blocked, so membership never exceeds it. */
    private void requireMemberCapacity(Organization org) {
        int limit = memberLimit(org);
        if (members.countByOrganizationId(org.getId()) >= limit)
            throw new PlanLimitException("ORG_MEMBER_LIMIT_REACHED",
                "This organization has reached its member limit (" + limit
                + "). The owner can upgrade to Premium for up to "
                + EntitlementService.PREMIUM_ORG_MEMBER_LIMIT + " members.");
    }

    @Autowired
    public OrganizationService(OrganizationRepository organizations,
                               OrganizationMemberRepository members,
                               OrganizationInviteRepository invites,
                               UserRepository users,
                               OwnerNotificationService notifications) {
        this.organizations = organizations;
        this.members = members;
        this.invites = invites;
        this.users = users;
        this.notifications = notifications;
    }

    public OrganizationService(OrganizationRepository organizations,
                               OrganizationMemberRepository members,
                               OrganizationInviteRepository invites,
                               UserRepository users) {
        this(organizations, members, invites, users, null);
    }

    // ---------------------------------------------------------------
    // Organization CRUD
    // ---------------------------------------------------------------

    public OrganizationDto create(UUID callerId, CreateOrganizationRequest req) {
        if (req == null || req.name() == null || req.name().isBlank()) {
            throw new BadRequestException("Organization name is required");
        }
        Organization org = new Organization();
        org.setCreatedById(callerId);
        org.setName(requireLength(req.name().trim(), 200, "name"));
        org.setSlug(resolveSlug(req.slug(), req.name(), null));
        org.setDescription(trimToNull(req.description(), 5000, "description"));
        org.setLogoUrl(safeUrl(req.logoUrl(), "logoUrl"));
        org.setCoverImageUrl(safeUrl(req.coverImageUrl(), "coverImageUrl"));
        org.setWebsiteUrl(safeUrl(req.websiteUrl(), "websiteUrl"));
        org.setLocation(trimToNull(req.location(), 150, "location"));
        org.setEmail(validEmailOrNull(req.email()));
        org.setVisibility(req.visibility() != null
                ? req.visibility() : OrganizationVisibility.PUBLIC);
        Organization saved = saveOrg(org);
        OrganizationMember owner = new OrganizationMember();
        owner.setOrganizationId(saved.getId());
        owner.setUserId(callerId);
        owner.setRole(OrganizationRole.OWNER);
        members.save(owner);
        return toDto(saved, OrganizationRole.OWNER);
    }

    @Transactional(readOnly = true)
    public List<OrganizationDto> listMine(UUID callerId) {
        List<OrganizationMember> mine = members.findByUserIdOrderByCreatedAtAsc(callerId);
        Map<UUID, Organization> byId = organizations
                .findByIdIn(mine.stream().map(OrganizationMember::getOrganizationId).toList())
                .stream().collect(Collectors.toMap(Organization::getId, Function.identity()));
        return mine.stream()
                .filter(m -> byId.containsKey(m.getOrganizationId()))
                .map(m -> toDto(byId.get(m.getOrganizationId()), m.getRole()))
                .toList();
    }

    @Transactional(readOnly = true)
    public OrganizationDto getMine(UUID callerId, UUID orgId) {
        OrganizationMember me = requireMember(callerId, orgId);
        return toDto(requireOrg(orgId), me.getRole());
    }

    public OrganizationDto update(UUID callerId, UUID orgId, UpdateOrganizationRequest req) {
        OrganizationMember me = requireMember(callerId, orgId);
        requireRole(me, OrganizationRole.EDITOR, "edit this organization");
        if (req == null) throw new BadRequestException("Request body is required");
        Organization org = requireOrg(orgId);
        // Slug/visibility are identity/privacy, not content: ADMIN+.
        boolean slugChange = req.slug() != null && !req.slug().isBlank()
                && !normalizeSlug(req.slug()).equals(org.getSlug());
        boolean visibilityChange = req.visibility() != null
                && req.visibility() != org.getVisibility();
        if ((slugChange || visibilityChange) && !me.getRole().atLeast(OrganizationRole.ADMIN)) {
            throw OrganizationException.forbidden(
                    "Only an owner or admin can change the organization URL or visibility");
        }
        if (req.name() != null) {
            if (req.name().isBlank()) throw new BadRequestException("Organization name is required");
            org.setName(requireLength(req.name().trim(), 200, "name"));
        }
        if (slugChange) org.setSlug(resolveSlug(req.slug(), null, orgId));
        if (req.description() != null) org.setDescription(trimToNull(req.description(), 5000, "description"));
        if (req.logoUrl() != null) org.setLogoUrl(safeUrl(req.logoUrl(), "logoUrl"));
        if (req.coverImageUrl() != null) org.setCoverImageUrl(safeUrl(req.coverImageUrl(), "coverImageUrl"));
        if (req.websiteUrl() != null) org.setWebsiteUrl(safeUrl(req.websiteUrl(), "websiteUrl"));
        if (req.location() != null) org.setLocation(trimToNull(req.location(), 150, "location"));
        if (req.email() != null) org.setEmail(validEmailOrNull(req.email()));
        if (req.visibility() != null) org.setVisibility(req.visibility());
        return toDto(saveOrg(org), me.getRole());
    }

    /** OWNER only. Members and invites go with it. */
    public void delete(UUID callerId, UUID orgId) {
        OrganizationMember me = requireMember(callerId, orgId);
        requireRole(me, OrganizationRole.OWNER, "delete this organization");
        invites.deleteByOrganizationId(orgId);
        members.deleteByOrganizationId(orgId);
        organizations.delete(requireOrg(orgId));
    }

    /** Public page data. PRIVATE (and unknown) slugs are a plain 404. */
    @Transactional(readOnly = true)
    public PublicOrganizationDto getPublic(String slug) {
        Organization org = organizations.findBySlug(normalizeSlug(slug == null ? "" : slug))
                .filter(o -> o.getVisibility() == OrganizationVisibility.PUBLIC)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        return new PublicOrganizationDto(org.getId(), org.getSlug(), org.getName(),
                org.getDescription(), org.getLogoUrl(), org.getCoverImageUrl(),
                org.getWebsiteUrl(), org.getLocation(), org.getEmail(),
                members.countByOrganizationId(org.getId()),
                org.getCreatedAt(), org.getUpdatedAt());
    }

    // ---------------------------------------------------------------
    // Members
    // ---------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<MemberDto> listMembers(UUID callerId, UUID orgId) {
        requireMember(callerId, orgId);
        List<OrganizationMember> rows = members.findByOrganizationIdOrderByCreatedAtAsc(orgId);
        Map<UUID, User> byId = users.findAllById(
                        rows.stream().map(OrganizationMember::getUserId).toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return rows.stream().map(m -> {
            User u = byId.get(m.getUserId());
            return new MemberDto(m.getUserId(),
                    u != null ? u.getUsername() : null,
                    u != null ? u.getDisplayName() : null,
                    m.getRole(), m.getCreatedAt());
        }).toList();
    }

    public MemberDto updateMemberRole(UUID callerId, UUID orgId, UUID targetUserId,
                                      UpdateMemberRoleRequest req) {
        OrganizationMember me = requireMember(callerId, orgId);
        if (req == null || req.role() == null) {
            throw new BadRequestException("role is required");
        }
        OrganizationMember target = requireTargetMember(orgId, targetUserId);
        requireCanManage(me, target, req.role());
        if (target.getRole() == OrganizationRole.OWNER
                && req.role() != OrganizationRole.OWNER
                && members.countByOrganizationIdAndRole(orgId, OrganizationRole.OWNER) <= 1) {
            throw OrganizationException.conflict("ORG_SOLE_OWNER",
                    "The sole owner cannot be demoted. Transfer ownership first.");
        }
        target.setRole(req.role());
        members.save(target);
        User u = users.findById(targetUserId).orElse(null);
        return new MemberDto(targetUserId, u != null ? u.getUsername() : null,
                u != null ? u.getDisplayName() : null, target.getRole(), target.getCreatedAt());
    }

    /** Remove another member. Removing yourself is /leave. */
    public void removeMember(UUID callerId, UUID orgId, UUID targetUserId) {
        OrganizationMember me = requireMember(callerId, orgId);
        if (callerId.equals(targetUserId)) {
            throw new BadRequestException("Use leave to remove yourself from the organization");
        }
        OrganizationMember target = requireTargetMember(orgId, targetUserId);
        requireCanManage(me, target, null);
        if (target.getRole() == OrganizationRole.OWNER
                && members.countByOrganizationIdAndRole(orgId, OrganizationRole.OWNER) <= 1) {
            throw OrganizationException.conflict("ORG_SOLE_OWNER",
                    "The sole owner cannot be removed. Transfer ownership first.");
        }
        members.delete(target);
    }

    public void leave(UUID callerId, UUID orgId) {
        OrganizationMember me = requireMember(callerId, orgId);
        if (me.getRole() == OrganizationRole.OWNER
                && members.countByOrganizationIdAndRole(orgId, OrganizationRole.OWNER) <= 1) {
            throw OrganizationException.conflict("ORG_SOLE_OWNER",
                    "The sole owner cannot leave. Transfer ownership or delete the organization.");
        }
        members.delete(me);
    }

    /** OWNER hands over: target becomes OWNER, caller becomes ADMIN. */
    public OrganizationDto transferOwnership(UUID callerId, UUID orgId,
                                             TransferOwnershipRequest req) {
        OrganizationMember me = requireMember(callerId, orgId);
        requireRole(me, OrganizationRole.OWNER, "transfer ownership of this organization");
        if (req == null || req.userId() == null) {
            throw new BadRequestException("userId is required");
        }
        if (callerId.equals(req.userId())) {
            throw new BadRequestException("You are already the owner");
        }
        OrganizationMember target = requireTargetMember(orgId, req.userId());
        target.setRole(OrganizationRole.OWNER);
        members.save(target);
        me.setRole(OrganizationRole.ADMIN);
        members.save(me);
        return toDto(requireOrg(orgId), OrganizationRole.ADMIN);
    }

    /**
     * Who may change/remove whom. OWNER: anyone. ADMIN: only members
     * below ADMIN, and only granting roles below ADMIN. Everyone else:
     * nobody. {@code newRole} null means removal.
     */
    private void requireCanManage(OrganizationMember me, OrganizationMember target,
                                  OrganizationRole newRole) {
        if (me.getRole() == OrganizationRole.OWNER) return;
        boolean adminScope = me.getRole() == OrganizationRole.ADMIN
                && !target.getRole().atLeast(OrganizationRole.ADMIN)
                && (newRole == null || !newRole.atLeast(OrganizationRole.ADMIN));
        if (!adminScope) {
            throw OrganizationException.forbidden(
                    "Your role cannot manage this member");
        }
    }

    // ---------------------------------------------------------------
    // Invites
    // ---------------------------------------------------------------

    public CreatedInviteDto createInvite(UUID callerId, UUID orgId, CreateInviteRequest req) {
        OrganizationMember me = requireMember(callerId, orgId);
        requireRole(me, OrganizationRole.ADMIN, "invite members to this organization");
        if (req == null) throw new BadRequestException("Request body is required");
        OrganizationRole role = req.role() != null ? req.role() : OrganizationRole.MEMBER;
        if (role == OrganizationRole.OWNER) {
            throw new BadRequestException(
                    "OWNER cannot be invited. Invite as ADMIN, then transfer ownership.");
        }
        User invitee = resolveInvitee(req);
        if (invitee.getId().equals(callerId)) {
            throw new BadRequestException("You cannot invite yourself");
        }
        if (!invitee.isActive()) {
            throw new ResourceNotFoundException("User not found");
        }
        if (members.findByOrganizationIdAndUserId(orgId, invitee.getId()).isPresent()) {
            throw OrganizationException.conflict("ORG_ALREADY_MEMBER",
                    "That user is already a member of this organization");
        }
        expireStalePending(orgId, invitee.getId());
        if (invites.existsByOrganizationIdAndInvitedUserIdAndStatus(
                orgId, invitee.getId(), OrganizationInviteStatus.PENDING)) {
            throw OrganizationException.conflict("ORG_INVITE_ALREADY_PENDING",
                    "That user already has a pending invite to this organization");
        }
        requireMemberCapacity(requireOrg(orgId));
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        OrganizationInvite invite = new OrganizationInvite();
        invite.setOrganizationId(orgId);
        invite.setInvitedUserId(invitee.getId());
        invite.setInvitedById(callerId);
        invite.setRole(role);
        invite.setStatus(OrganizationInviteStatus.PENDING);
        invite.setTokenHash(sha256Hex(token));
        invite.setExpiresAt(Instant.now().plus(INVITE_TTL));
        OrganizationInvite saved = invites.save(invite);
        Organization org = requireOrg(orgId);
        if (notifications != null) {
            notifications.notifyOwner(invitee.getId(),
                    "Organization invite: " + org.getName(),
                    "You were invited to join " + org.getName() + " as " + role.name() + ".",
                    "INFO", "MEDIUM", "ORGANIZATION_INVITE", "/dashboard/organizations");
        }
        return new CreatedInviteDto(toInviteDto(saved, org), token);
    }

    public List<InviteDto> listOrgInvites(UUID callerId, UUID orgId) {
        OrganizationMember me = requireMember(callerId, orgId);
        requireRole(me, OrganizationRole.ADMIN, "view invites for this organization");
        Organization org = requireOrg(orgId);
        List<OrganizationInvite> rows = invites.findByOrganizationIdOrderByCreatedAtDesc(orgId);
        rows.forEach(this::refreshExpiry);
        return rows.stream().map(i -> toInviteDto(i, org)).toList();
    }

    public InviteDto revokeInvite(UUID callerId, UUID orgId, UUID inviteId) {
        OrganizationMember me = requireMember(callerId, orgId);
        requireRole(me, OrganizationRole.ADMIN, "revoke invites for this organization");
        OrganizationInvite invite = invites.findById(inviteId)
                .filter(i -> i.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Invite not found"));
        refreshExpiry(invite);
        if (invite.getStatus() != OrganizationInviteStatus.PENDING) {
            throw OrganizationException.conflict("ORG_INVITE_NOT_PENDING",
                    "Only a pending invite can be revoked");
        }
        invite.setStatus(OrganizationInviteStatus.REVOKED);
        invite.setRespondedAt(Instant.now());
        return toInviteDto(invites.save(invite), requireOrg(orgId));
    }

    /** Invites addressed to the caller, newest first, all statuses. */
    public List<InviteDto> listMyInvites(UUID callerId) {
        List<OrganizationInvite> rows = invites.findByInvitedUserIdOrderByCreatedAtDesc(callerId);
        rows.forEach(this::refreshExpiry);
        Map<UUID, Organization> byId = organizations.findByIdIn(
                        rows.stream().map(OrganizationInvite::getOrganizationId).distinct().toList())
                .stream().collect(Collectors.toMap(Organization::getId, Function.identity()));
        return rows.stream()
                .filter(i -> byId.containsKey(i.getOrganizationId()))
                .map(i -> toInviteDto(i, byId.get(i.getOrganizationId())))
                .toList();
    }

    public OrganizationDto acceptInvite(UUID callerId, UUID inviteId) {
        OrganizationInvite invite = invites.findById(inviteId)
                .filter(i -> i.getInvitedUserId().equals(callerId))
                .orElseThrow(() -> new ResourceNotFoundException("Invite not found"));
        return accept(callerId, invite);
    }

    public OrganizationDto acceptInviteByToken(UUID callerId, String token) {
        if (token == null || token.isBlank()) {
            throw new BadRequestException("token is required");
        }
        OrganizationInvite invite = invites.findByTokenHash(sha256Hex(token.trim()))
                .filter(i -> i.getInvitedUserId().equals(callerId))
                .orElseThrow(() -> new ResourceNotFoundException("Invite not found"));
        return accept(callerId, invite);
    }

    public InviteDto declineInvite(UUID callerId, UUID inviteId) {
        OrganizationInvite invite = invites.findById(inviteId)
                .filter(i -> i.getInvitedUserId().equals(callerId))
                .orElseThrow(() -> new ResourceNotFoundException("Invite not found"));
        refreshExpiry(invite);
        if (invite.getStatus() != OrganizationInviteStatus.PENDING) {
            throw OrganizationException.conflict("ORG_INVITE_NOT_PENDING",
                    "This invite is no longer pending");
        }
        invite.setStatus(OrganizationInviteStatus.DECLINED);
        invite.setRespondedAt(Instant.now());
        OrganizationInvite saved = invites.save(invite);
        return toInviteDto(saved, requireOrg(saved.getOrganizationId()));
    }

    private OrganizationDto accept(UUID callerId, OrganizationInvite invite) {
        refreshExpiry(invite);
        if (invite.getStatus() == OrganizationInviteStatus.EXPIRED) {
            throw OrganizationException.conflict("ORG_INVITE_EXPIRED",
                    "This invite has expired. Ask an admin to invite you again.");
        }
        if (invite.getStatus() != OrganizationInviteStatus.PENDING) {
            throw OrganizationException.conflict("ORG_INVITE_NOT_PENDING",
                    "This invite is no longer pending");
        }
        Organization org = requireOrg(invite.getOrganizationId());
        if (members.findByOrganizationIdAndUserId(org.getId(), callerId).isEmpty())
            requireMemberCapacity(org);
        OrganizationMember membership = members
                .findByOrganizationIdAndUserId(org.getId(), callerId)
                .orElseGet(() -> {
                    OrganizationMember m = new OrganizationMember();
                    m.setOrganizationId(org.getId());
                    m.setUserId(callerId);
                    m.setRole(invite.getRole());
                    return members.save(m);
                });
        invite.setStatus(OrganizationInviteStatus.ACCEPTED);
        invite.setRespondedAt(Instant.now());
        invites.save(invite);
        if (notifications != null && !invite.getInvitedById().equals(callerId)) {
            String username = users.findById(callerId).map(User::getUsername).orElse("A user");
            notifications.notifyOwner(invite.getInvitedById(),
                    "Invite accepted: " + org.getName(),
                    username + " joined " + org.getName() + " as "
                            + membership.getRole().name() + ".",
                    "INFO", "LOW", "ORGANIZATION_INVITE", "/dashboard/organizations");
        }
        return toDto(org, membership.getRole());
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    private Organization requireOrg(UUID orgId) {
        return organizations.findById(orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
    }

    /** Isolation gate: non-members cannot distinguish missing from forbidden. */
    private OrganizationMember requireMember(UUID callerId, UUID orgId) {
        return members.findByOrganizationIdAndUserId(orgId, callerId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
    }

    private OrganizationMember requireTargetMember(UUID orgId, UUID userId) {
        return members.findByOrganizationIdAndUserId(orgId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found"));
    }

    private void requireRole(OrganizationMember me, OrganizationRole minimum, String action) {
        if (!me.getRole().atLeast(minimum)) {
            throw OrganizationException.forbidden(
                    "Your role (" + me.getRole().name() + ") cannot " + action);
        }
    }

    private User resolveInvitee(CreateInviteRequest req) {
        boolean hasUsername = req.username() != null && !req.username().isBlank();
        boolean hasEmail = req.email() != null && !req.email().isBlank();
        if (hasUsername == hasEmail) {
            throw new BadRequestException("Provide exactly one of username or email");
        }
        return (hasUsername
                ? users.findByUsernameIgnoreCase(req.username().trim())
                : users.findByEmailIgnoreCase(req.email().trim()))
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    /** A stale PENDING row must not block a fresh invite (partial unique
     *  index in V22) nor read as still-valid. */
    private void expireStalePending(UUID orgId, UUID userId) {
        invites.findByOrganizationIdOrderByCreatedAtDesc(orgId).stream()
                .filter(i -> i.getInvitedUserId().equals(userId))
                .forEach(this::refreshExpiry);
    }

    private void refreshExpiry(OrganizationInvite invite) {
        if (invite.getStatus() == OrganizationInviteStatus.PENDING
                && invite.getExpiresAt() != null
                && invite.getExpiresAt().isBefore(Instant.now())) {
            invite.setStatus(OrganizationInviteStatus.EXPIRED);
            invites.save(invite);
        }
    }

    private Organization saveOrg(Organization org) {
        try {
            return organizations.saveAndFlush(org);
        } catch (DataIntegrityViolationException e) {
            // Slug unique index lost a race against the exists-check.
            throw OrganizationException.conflict("ORG_SLUG_TAKEN",
                    "That organization URL is already taken");
        }
    }

    private String resolveSlug(String requested, String nameForDerived, UUID selfId) {
        boolean explicit = requested != null && !requested.isBlank();
        String slug = explicit ? normalizeSlug(requested) : slugify(nameForDerived);
        if (slug.length() < 3 || slug.length() > 60 || !SLUG_PATTERN.matcher(slug).matches()) {
            throw new BadRequestException(
                    "Organization URL must be 3-60 characters: lowercase letters, "
                            + "numbers and single hyphens");
        }
        if (RESERVED_SLUGS.contains(slug)) {
            throw new BadRequestException("That organization URL is reserved");
        }
        boolean taken = selfId == null
                ? organizations.existsBySlug(slug)
                : organizations.existsBySlugAndIdNot(slug, selfId);
        if (taken) {
            throw OrganizationException.conflict("ORG_SLUG_TAKEN",
                    "That organization URL is already taken");
        }
        return slug;
    }

    static String normalizeSlug(String slug) {
        return slug.trim().toLowerCase(Locale.ROOT);
    }

    static String slugify(String name) {
        String slug = name.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return slug.length() > 60 ? slug.substring(0, 60).replaceAll("-+$", "") : slug;
    }

    static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private OrganizationDto toDto(Organization org, OrganizationRole myRole) {
        return new OrganizationDto(org.getId(), org.getSlug(), org.getName(),
                org.getDescription(), org.getLogoUrl(), org.getCoverImageUrl(),
                org.getWebsiteUrl(), org.getLocation(), org.getEmail(),
                org.getVisibility(), myRole, members.countByOrganizationId(org.getId()),
                org.getCreatedAt(), org.getUpdatedAt());
    }

    private InviteDto toInviteDto(OrganizationInvite invite, Organization org) {
        String invited = users.findById(invite.getInvitedUserId())
                .map(User::getUsername).orElse(null);
        String invitedBy = users.findById(invite.getInvitedById())
                .map(User::getUsername).orElse(null);
        return new InviteDto(invite.getId(), org.getId(), org.getSlug(), org.getName(),
                invited, invitedBy, invite.getRole(), invite.getStatus(),
                invite.getExpiresAt(), invite.getCreatedAt());
    }

    private static String requireLength(String value, int max, String field) {
        if (value.length() > max) {
            throw new BadRequestException(field + " must be at most " + max + " characters");
        }
        return value;
    }

    private static String trimToNull(String value, int max, String field) {
        if (value == null || value.isBlank()) return null;
        return requireLength(value.trim(), max, field);
    }

    private static String safeUrl(String value, String field) {
        String url = trimToNull(value, 1000, field);
        if (url != null && !url.matches("https?://[^\\s]+")) {
            throw new BadRequestException(field + " must be an http(s) URL");
        }
        return url;
    }

    private static String validEmailOrNull(String value) {
        String email = trimToNull(value, 255, "email");
        if (email != null && !EMAIL_PATTERN.matcher(email).matches()) {
            throw new BadRequestException("email must be a valid email address");
        }
        return email;
    }
}
