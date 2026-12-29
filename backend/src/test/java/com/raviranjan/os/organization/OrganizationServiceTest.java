package com.raviranjan.os.organization;

import com.raviranjan.os.domain.entity.Organization;
import com.raviranjan.os.domain.entity.OrganizationInvite;
import com.raviranjan.os.domain.entity.OrganizationMember;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationInviteStatus;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationRole;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationVisibility;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.organization.OrganizationDtos.*;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.OrganizationException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.OrganizationInviteRepository;
import com.raviranjan.os.repository.OrganizationMemberRepository;
import com.raviranjan.os.repository.OrganizationRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.service.OrganizationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/** VEYRA Phase 2: slug rules, tenant isolation, role matrix, invites. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrganizationServiceTest {
    @Mock OrganizationRepository organizations;
    @Mock OrganizationMemberRepository members;
    @Mock OrganizationInviteRepository invites;
    @Mock UserRepository users;

    final Map<UUID, Organization> orgStore = new LinkedHashMap<>();
    final List<OrganizationMember> memberStore = new ArrayList<>();
    final Map<UUID, OrganizationInvite> inviteStore = new LinkedHashMap<>();
    final Map<UUID, User> userStore = new LinkedHashMap<>();

    UUID alice, bob, carol, dave, erin, frank;
    OrganizationService svc;

    private UUID addUser(String username) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setUsername(username);
        u.setEmail(username + "@example.com");
        u.setDisplayName(username);
        u.setStatus(UserStatus.ACTIVE);
        userStore.put(u.getId(), u);
        return u.getId();
    }

    @BeforeEach void setUp() {
        alice = addUser("alice"); bob = addUser("bob"); carol = addUser("carol");
        dave = addUser("dave"); erin = addUser("erin"); frank = addUser("frank");
        svc = new OrganizationService(organizations, members, invites, users);
        // Phase E: these fixtures seed >5 members, so the owner is Premium
        // (50-member cap); free-cap behaviour is covered in PlanLimitsPhaseETest.
        var ent = org.mockito.Mockito.mock(
            com.raviranjan.os.service.EntitlementService.class);
        org.mockito.Mockito.when(ent.orgMemberLimit(org.mockito.ArgumentMatchers.any()))
            .thenReturn(com.raviranjan.os.service.EntitlementService.PREMIUM_ORG_MEMBER_LIMIT);
        svc.setEntitlements(ent);

        when(organizations.saveAndFlush(any())).thenAnswer(i -> {
            Organization o = i.getArgument(0);
            if (o.getId() == null) o.setId(UUID.randomUUID());
            orgStore.put(o.getId(), o); return o;
        });
        when(organizations.findById(any())).thenAnswer(i ->
                Optional.ofNullable(orgStore.get(i.getArgument(0))));
        when(organizations.findBySlug(any())).thenAnswer(i -> orgStore.values().stream()
                .filter(o -> o.getSlug().equals(i.getArgument(0))).findFirst());
        when(organizations.existsBySlug(any())).thenAnswer(i -> orgStore.values().stream()
                .anyMatch(o -> o.getSlug().equals(i.getArgument(0))));
        when(organizations.existsBySlugAndIdNot(any(), any())).thenAnswer(i ->
                orgStore.values().stream().anyMatch(o -> o.getSlug().equals(i.getArgument(0))
                        && !o.getId().equals(i.getArgument(1))));
        when(organizations.findByIdIn(any())).thenAnswer(i -> {
            Collection<UUID> ids = i.getArgument(0);
            return orgStore.values().stream().filter(o -> ids.contains(o.getId())).toList();
        });
        doAnswer(i -> {
            orgStore.remove(((Organization) i.getArgument(0)).getId()); return null;
        }).when(organizations).delete(any());

        when(members.save(any())).thenAnswer(i -> {
            OrganizationMember m = i.getArgument(0);
            if (m.getId() == null) { m.setId(UUID.randomUUID()); memberStore.add(m); }
            return m;
        });
        when(members.findByOrganizationIdAndUserId(any(), any())).thenAnswer(i ->
                memberStore.stream().filter(m -> m.getOrganizationId().equals(i.getArgument(0))
                        && m.getUserId().equals(i.getArgument(1))).findFirst());
        when(members.findByOrganizationIdOrderByCreatedAtAsc(any())).thenAnswer(i ->
                memberStore.stream().filter(m -> m.getOrganizationId().equals(i.getArgument(0))).toList());
        when(members.findByUserIdOrderByCreatedAtAsc(any())).thenAnswer(i ->
                memberStore.stream().filter(m -> m.getUserId().equals(i.getArgument(0))).toList());
        when(members.countByOrganizationId(any())).thenAnswer(i ->
                memberStore.stream().filter(m -> m.getOrganizationId().equals(i.getArgument(0))).count());
        when(members.countByOrganizationIdAndRole(any(), any())).thenAnswer(i ->
                memberStore.stream().filter(m -> m.getOrganizationId().equals(i.getArgument(0))
                        && m.getRole() == i.getArgument(1)).count());
        doAnswer(i -> { memberStore.remove(i.getArgument(0)); return null; }).when(members).delete(any());
        doAnswer(i -> {
            memberStore.removeIf(m -> m.getOrganizationId().equals(i.getArgument(0))); return null;
        }).when(members).deleteByOrganizationId(any());

        when(invites.save(any())).thenAnswer(i -> {
            OrganizationInvite inv = i.getArgument(0);
            if (inv.getId() == null) inv.setId(UUID.randomUUID());
            inviteStore.put(inv.getId(), inv); return inv;
        });
        when(invites.findById(any())).thenAnswer(i ->
                Optional.ofNullable(inviteStore.get(i.getArgument(0))));
        when(invites.findByTokenHash(any())).thenAnswer(i -> inviteStore.values().stream()
                .filter(inv -> inv.getTokenHash().equals(i.getArgument(0))).findFirst());
        when(invites.findByOrganizationIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
                inviteStore.values().stream()
                        .filter(inv -> inv.getOrganizationId().equals(i.getArgument(0))).toList());
        when(invites.findByInvitedUserIdOrderByCreatedAtDesc(any())).thenAnswer(i ->
                inviteStore.values().stream()
                        .filter(inv -> inv.getInvitedUserId().equals(i.getArgument(0))).toList());
        when(invites.existsByOrganizationIdAndInvitedUserIdAndStatus(any(), any(), any()))
                .thenAnswer(i -> inviteStore.values().stream().anyMatch(inv ->
                        inv.getOrganizationId().equals(i.getArgument(0))
                                && inv.getInvitedUserId().equals(i.getArgument(1))
                                && inv.getStatus() == i.getArgument(2)));
        doAnswer(i -> {
            inviteStore.values().removeIf(inv -> inv.getOrganizationId().equals(i.getArgument(0)));
            return null;
        }).when(invites).deleteByOrganizationId(any());

        when(users.findById(any())).thenAnswer(i ->
                Optional.ofNullable(userStore.get(i.getArgument(0))));
        when(users.findAllById(any())).thenAnswer(i -> {
            Collection<UUID> ids = i.getArgument(0);
            return userStore.values().stream().filter(u -> ids.contains(u.getId())).toList();
        });
        when(users.findByUsernameIgnoreCase(any())).thenAnswer(i -> userStore.values().stream()
                .filter(u -> u.getUsername().equalsIgnoreCase(i.getArgument(0))).findFirst());
        when(users.findByEmailIgnoreCase(any())).thenAnswer(i -> userStore.values().stream()
                .filter(u -> u.getEmail().equalsIgnoreCase(i.getArgument(0))).findFirst());
    }

    private OrganizationDto createOrg(UUID owner, String name) {
        return svc.create(owner, new CreateOrganizationRequest(name, null, "About",
                null, null, null, null, null, null));
    }

    private void addMember(UUID orgId, UUID userId, OrganizationRole role) {
        OrganizationMember m = new OrganizationMember();
        m.setOrganizationId(orgId); m.setUserId(userId); m.setRole(role);
        members.save(m);
    }

    /** Org owned by alice with bob=ADMIN, carol=EDITOR, dave=MEMBER, erin=VIEWER. */
    private UUID fullOrg() {
        UUID orgId = createOrg(alice, "Acme Labs").id();
        addMember(orgId, bob, OrganizationRole.ADMIN);
        addMember(orgId, carol, OrganizationRole.EDITOR);
        addMember(orgId, dave, OrganizationRole.MEMBER);
        addMember(orgId, erin, OrganizationRole.VIEWER);
        return orgId;
    }

    private UpdateOrganizationRequest rename(String name) {
        return new UpdateOrganizationRequest(name, null, null, null, null, null, null, null, null);
    }

    // ---- create / slug ----

    @Test void createSlugifiesAndCallerIsOwner() {
        OrganizationDto dto = createOrg(alice, "Acme Labs, Inc!");
        assertEquals("acme-labs-inc", dto.slug());
        assertEquals(OrganizationRole.OWNER, dto.myRole());
        assertEquals(OrganizationVisibility.PUBLIC, dto.visibility());
        assertEquals(1, dto.memberCount());
        assertEquals(1, svc.listMine(alice).size());
        assertTrue(svc.listMine(frank).isEmpty());
    }

    @Test void slugReservedInvalidAndTaken() {
        assertThrows(BadRequestException.class, () -> svc.create(alice,
                new CreateOrganizationRequest("X", "admin", null, null, null, null, null, null, null)));
        assertThrows(BadRequestException.class, () -> svc.create(alice,
                new CreateOrganizationRequest("X", "ab", null, null, null, null, null, null, null)));
        assertThrows(BadRequestException.class, () -> svc.create(alice,
                new CreateOrganizationRequest("X", "bad_slug!", null, null, null, null, null, null, null)));
        createOrg(alice, "Acme Labs");
        OrganizationException taken = assertThrows(OrganizationException.class,
                () -> svc.create(bob, new CreateOrganizationRequest("Other", "ACME-LABS",
                        null, null, null, null, null, null, null)));
        assertEquals("ORG_SLUG_TAKEN", taken.getCode());
        assertEquals(409, taken.getStatus().value());
    }

    @Test void createValidation() {
        assertThrows(BadRequestException.class, () -> createOrg(alice, "  "));
        assertThrows(BadRequestException.class, () -> svc.create(alice,
                new CreateOrganizationRequest("Acme", null, null, "javascript:alert(1)",
                        null, null, null, null, null)));
        assertThrows(BadRequestException.class, () -> svc.create(alice,
                new CreateOrganizationRequest("Acme", null, null, null, null, null,
                        null, "not-an-email", null)));
    }

    // ---- isolation + public ----

    @Test void nonMemberGets404Everywhere() {
        UUID orgId = fullOrg();
        assertThrows(ResourceNotFoundException.class, () -> svc.getMine(frank, orgId));
        assertThrows(ResourceNotFoundException.class, () -> svc.update(frank, orgId, rename("Hijack")));
        assertThrows(ResourceNotFoundException.class, () -> svc.delete(frank, orgId));
        assertThrows(ResourceNotFoundException.class, () -> svc.listMembers(frank, orgId));
        assertThrows(ResourceNotFoundException.class, () -> svc.leave(frank, orgId));
        assertThrows(ResourceNotFoundException.class, () -> svc.createInvite(frank, orgId,
                new CreateInviteRequest("frank", null, null)));
        assertThrows(ResourceNotFoundException.class, () -> svc.getMine(alice, UUID.randomUUID()));
    }

    @Test void publicOrgVisiblePrivateOrg404() {
        UUID orgId = fullOrg();
        var pub = svc.getPublic("ACME-LABS");
        assertEquals("Acme Labs", pub.name());
        assertEquals(5, pub.memberCount());
        svc.update(alice, orgId, new UpdateOrganizationRequest(null, null, null, null,
                null, null, null, null, OrganizationVisibility.PRIVATE));
        assertThrows(ResourceNotFoundException.class, () -> svc.getPublic("acme-labs"));
        // Members still read it through the member API.
        assertEquals(OrganizationVisibility.PRIVATE, svc.getMine(erin, orgId).visibility());
        assertThrows(ResourceNotFoundException.class, () -> svc.getPublic("no-such-org"));
    }

    // ---- role matrix: edit / delete ----

    @Test void editMatrix() {
        UUID orgId = fullOrg();
        assertEquals("Acme Two", svc.update(carol, orgId, rename("Acme Two")).name()); // EDITOR
        assertEquals("Acme Three", svc.update(bob, orgId, rename("Acme Three")).name()); // ADMIN
        assertEquals(403, assertThrows(OrganizationException.class,
                () -> svc.update(dave, orgId, rename("Nope"))).getStatus().value()); // MEMBER
        assertThrows(OrganizationException.class, () -> svc.update(erin, orgId, rename("Nope"))); // VIEWER
        // EDITOR cannot change slug/visibility; ADMIN can.
        assertThrows(OrganizationException.class, () -> svc.update(carol, orgId,
                new UpdateOrganizationRequest(null, "new-slug", null, null, null, null, null, null, null)));
        assertThrows(OrganizationException.class, () -> svc.update(carol, orgId,
                new UpdateOrganizationRequest(null, null, null, null, null, null, null, null,
                        OrganizationVisibility.PRIVATE)));
        assertEquals("new-slug", svc.update(bob, orgId,
                new UpdateOrganizationRequest(null, "new-slug", null, null, null, null, null, null, null)).slug());
    }

    @Test void deleteOwnerOnlyAndCascades() {
        UUID orgId = fullOrg();
        svc.createInvite(alice, orgId, new CreateInviteRequest("frank", null, null));
        assertThrows(OrganizationException.class, () -> svc.delete(bob, orgId)); // ADMIN
        assertThrows(OrganizationException.class, () -> svc.delete(carol, orgId));
        svc.delete(alice, orgId);
        assertTrue(orgStore.isEmpty());
        assertTrue(memberStore.isEmpty());
        assertTrue(inviteStore.isEmpty());
        assertThrows(ResourceNotFoundException.class, () -> svc.getPublic("acme-labs"));
    }

    // ---- role matrix: member management ----

    @Test void memberRoleChangeMatrix() {
        UUID orgId = fullOrg();
        // ADMIN manages below-ADMIN members, granting below-ADMIN roles.
        assertEquals(OrganizationRole.EDITOR, svc.updateMemberRole(bob, orgId, dave,
                new UpdateMemberRoleRequest(OrganizationRole.EDITOR)).role());
        assertThrows(OrganizationException.class, () -> svc.updateMemberRole(bob, orgId, dave,
                new UpdateMemberRoleRequest(OrganizationRole.ADMIN)));
        assertThrows(OrganizationException.class, () -> svc.updateMemberRole(bob, orgId, alice,
                new UpdateMemberRoleRequest(OrganizationRole.MEMBER))); // cannot touch OWNER
        // EDITOR/MEMBER/VIEWER manage nobody.
        assertThrows(OrganizationException.class, () -> svc.updateMemberRole(carol, orgId, dave,
                new UpdateMemberRoleRequest(OrganizationRole.VIEWER)));
        assertThrows(OrganizationException.class, () -> svc.updateMemberRole(erin, orgId, dave,
                new UpdateMemberRoleRequest(OrganizationRole.VIEWER)));
        // OWNER can grant ADMIN and OWNER (co-owner), demote admins.
        assertEquals(OrganizationRole.ADMIN, svc.updateMemberRole(alice, orgId, carol,
                new UpdateMemberRoleRequest(OrganizationRole.ADMIN)).role());
        assertEquals(OrganizationRole.OWNER, svc.updateMemberRole(alice, orgId, bob,
                new UpdateMemberRoleRequest(OrganizationRole.OWNER)).role());
        // Unknown target member is 404.
        assertThrows(ResourceNotFoundException.class, () -> svc.updateMemberRole(alice, orgId, frank,
                new UpdateMemberRoleRequest(OrganizationRole.MEMBER)));
    }

    @Test void soleOwnerProtectionsAndTransfer() {
        UUID orgId = fullOrg();
        assertEquals("ORG_SOLE_OWNER", assertThrows(OrganizationException.class,
                () -> svc.leave(alice, orgId)).getCode());
        assertThrows(OrganizationException.class, () -> svc.updateMemberRole(alice, orgId, alice,
                new UpdateMemberRoleRequest(OrganizationRole.ADMIN)));
        assertThrows(OrganizationException.class,
                () -> svc.transferOwnership(bob, orgId, new TransferOwnershipRequest(carol)));
        OrganizationDto after = svc.transferOwnership(alice, orgId, new TransferOwnershipRequest(bob));
        assertEquals(OrganizationRole.ADMIN, after.myRole());
        assertEquals(OrganizationRole.OWNER, svc.getMine(bob, orgId).myRole());
        // Former owner (now ADMIN) may leave.
        svc.leave(alice, orgId);
        assertThrows(ResourceNotFoundException.class, () -> svc.getMine(alice, orgId));
    }

    @Test void removeAndLeaveMatrix() {
        UUID orgId = fullOrg();
        assertThrows(OrganizationException.class, () -> svc.removeMember(bob, orgId, alice)); // ADMIN vs OWNER
        assertThrows(OrganizationException.class, () -> svc.removeMember(carol, orgId, dave)); // EDITOR
        assertThrows(BadRequestException.class, () -> svc.removeMember(bob, orgId, bob)); // self = leave
        svc.removeMember(bob, orgId, erin); // ADMIN removes VIEWER
        assertThrows(ResourceNotFoundException.class, () -> svc.getMine(erin, orgId));
        svc.leave(dave, orgId); // MEMBER leaves
        assertEquals(3, svc.listMembers(alice, orgId).size());
        svc.removeMember(alice, orgId, bob); // OWNER removes ADMIN
        assertEquals(2, svc.listMembers(alice, orgId).size());
    }

    // ---- invites ----

    @Test void inviteAcceptFlowTokenHashed() {
        UUID orgId = fullOrg();
        CreatedInviteDto created = svc.createInvite(bob, orgId,
                new CreateInviteRequest("frank", null, OrganizationRole.EDITOR));
        assertEquals(OrganizationInviteStatus.PENDING, created.invite().status());
        assertEquals("frank", created.invite().invitedUsername());
        assertNotNull(created.token());
        OrganizationInvite stored = inviteStore.get(created.invite().id());
        assertNotEquals(created.token(), stored.getTokenHash());
        assertEquals(64, stored.getTokenHash().length()); // SHA-256 hex
        assertTrue(stored.getExpiresAt().isAfter(Instant.now()));

        // Only the invited user sees/accepts it; others get 404.
        assertEquals(1, svc.listMyInvites(frank).size());
        assertTrue(svc.listMyInvites(erin).isEmpty());
        assertThrows(ResourceNotFoundException.class,
                () -> svc.acceptInvite(erin, created.invite().id()));
        assertThrows(ResourceNotFoundException.class,
                () -> svc.acceptInviteByToken(erin, created.token()));

        OrganizationDto joined = svc.acceptInviteByToken(frank, created.token());
        assertEquals(OrganizationRole.EDITOR, joined.myRole());
        assertEquals(OrganizationInviteStatus.ACCEPTED,
                inviteStore.get(created.invite().id()).getStatus());
        // Re-accept is a conflict, not a duplicate membership.
        assertThrows(OrganizationException.class,
                () -> svc.acceptInvite(frank, created.invite().id()));
        assertEquals(6, svc.listMembers(alice, orgId).size());
    }

    @Test void inviteByEmailDeclineAndRevoke() {
        UUID orgId = fullOrg();
        CreatedInviteDto byEmail = svc.createInvite(alice, orgId,
                new CreateInviteRequest(null, "FRANK@example.com", null));
        assertEquals(OrganizationRole.MEMBER, byEmail.invite().role()); // default
        InviteDto declined = svc.declineInvite(frank, byEmail.invite().id());
        assertEquals(OrganizationInviteStatus.DECLINED, declined.status());
        // After decline a fresh invite is allowed, then revoked by ADMIN.
        CreatedInviteDto again = svc.createInvite(bob, orgId,
                new CreateInviteRequest("frank", null, OrganizationRole.VIEWER));
        assertThrows(OrganizationException.class,
                () -> svc.revokeInvite(carol, orgId, again.invite().id())); // EDITOR
        assertEquals(OrganizationInviteStatus.REVOKED,
                svc.revokeInvite(bob, orgId, again.invite().id()).status());
        assertThrows(OrganizationException.class,
                () -> svc.acceptInvite(frank, again.invite().id()));
        assertEquals(2, svc.listOrgInvites(alice, orgId).size());
        assertThrows(OrganizationException.class, () -> svc.listOrgInvites(carol, orgId));
    }

    @Test void inviteValidationAndConflicts() {
        UUID orgId = fullOrg();
        assertThrows(OrganizationException.class, () -> svc.createInvite(carol, orgId,
                new CreateInviteRequest("frank", null, null))); // EDITOR cannot invite
        assertThrows(OrganizationException.class, () -> svc.createInvite(dave, orgId,
                new CreateInviteRequest("frank", null, null))); // MEMBER
        assertThrows(OrganizationException.class, () -> svc.createInvite(erin, orgId,
                new CreateInviteRequest("frank", null, null))); // VIEWER
        assertThrows(BadRequestException.class, () -> svc.createInvite(alice, orgId,
                new CreateInviteRequest("frank", null, OrganizationRole.OWNER)));
        assertThrows(BadRequestException.class, () -> svc.createInvite(alice, orgId,
                new CreateInviteRequest("frank", "frank@example.com", null))); // both
        assertThrows(BadRequestException.class, () -> svc.createInvite(alice, orgId,
                new CreateInviteRequest(null, null, null))); // neither
        assertThrows(BadRequestException.class, () -> svc.createInvite(alice, orgId,
                new CreateInviteRequest("alice", null, null))); // self
        assertThrows(ResourceNotFoundException.class, () -> svc.createInvite(alice, orgId,
                new CreateInviteRequest("ghost", null, null))); // unknown user
        assertEquals("ORG_ALREADY_MEMBER", assertThrows(OrganizationException.class,
                () -> svc.createInvite(alice, orgId,
                        new CreateInviteRequest("bob", null, null))).getCode());
        svc.createInvite(alice, orgId, new CreateInviteRequest("frank", null, null));
        assertEquals("ORG_INVITE_ALREADY_PENDING", assertThrows(OrganizationException.class,
                () -> svc.createInvite(bob, orgId,
                        new CreateInviteRequest("frank", null, null))).getCode());
    }

    @Test void expiredInviteCannotAcceptAndDoesNotBlockReinvite() {
        UUID orgId = fullOrg();
        CreatedInviteDto created = svc.createInvite(alice, orgId,
                new CreateInviteRequest("frank", null, null));
        inviteStore.get(created.invite().id()).setExpiresAt(Instant.now().minusSeconds(60));
        assertEquals("ORG_INVITE_EXPIRED", assertThrows(OrganizationException.class,
                () -> svc.acceptInvite(frank, created.invite().id())).getCode());
        assertEquals(OrganizationInviteStatus.EXPIRED,
                svc.listMyInvites(frank).get(0).status());
        // Fresh invite after expiry works.
        CreatedInviteDto fresh = svc.createInvite(alice, orgId,
                new CreateInviteRequest("frank", null, OrganizationRole.MEMBER));
        assertEquals(OrganizationRole.MEMBER,
                svc.acceptInvite(frank, fresh.invite().id()).myRole());
    }
}
