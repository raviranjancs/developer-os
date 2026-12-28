package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.organization.OrganizationDtos.*;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.OrganizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * VEYRA Phase 2 organizations. Member API under /api/v1/me/** (USER role
 * gate in SecurityConfig; caller id always from the JWT, never the
 * body) plus the public page read. Non-members get 404 for private and
 * public orgs alike on the member API; members without the role get
 * 403 ORG_FORBIDDEN. See OrganizationService for the permission matrix.
 */
@RestController
@Tag(name = "Organizations", description = "VEYRA Phase 2 organizations, members and invites")
public class OrganizationController {

    private final OrganizationService service;

    public OrganizationController(OrganizationService service) {
        this.service = service;
    }

    private UUID caller(Authentication a) {
        if (a != null && a.getPrincipal() instanceof UserPrincipal p && !p.isAdmin()) {
            return p.getId();
        }
        throw new AccessDeniedException("User access required");
    }

    @PostMapping("/api/v1/me/organizations")
    @Operation(summary = "Create an organization; caller becomes OWNER")
    public ResponseEntity<ApiResponse<OrganizationDto>> create(
            @RequestBody CreateOrganizationRequest req, Authentication a) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Created", service.create(caller(a), req)));
    }

    @GetMapping("/api/v1/me/organizations")
    @Operation(summary = "Organizations the caller belongs to, with myRole")
    public ResponseEntity<ApiResponse<List<OrganizationDto>>> listMine(Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.listMine(caller(a))));
    }

    @GetMapping("/api/v1/me/organizations/{id}")
    @Operation(summary = "One organization the caller belongs to (404 for non-members)")
    public ResponseEntity<ApiResponse<OrganizationDto>> get(
            @PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.getMine(caller(a), id)));
    }

    @PutMapping("/api/v1/me/organizations/{id}")
    @Operation(summary = "Edit profile (EDITOR+); slug/visibility need ADMIN+")
    public ResponseEntity<ApiResponse<OrganizationDto>> update(
            @PathVariable UUID id, @RequestBody UpdateOrganizationRequest req,
            Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.update(caller(a), id, req)));
    }

    @DeleteMapping("/api/v1/me/organizations/{id}")
    @Operation(summary = "Delete the organization (OWNER only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> delete(
            @PathVariable UUID id, Authentication a) {
        service.delete(caller(a), id);
        return ResponseEntity.ok(ApiResponse.success("Deleted", Map.of("deleted", true)));
    }

    @PostMapping("/api/v1/me/organizations/{id}/leave")
    @Operation(summary = "Leave the organization (sole OWNER cannot)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> leave(
            @PathVariable UUID id, Authentication a) {
        service.leave(caller(a), id);
        return ResponseEntity.ok(ApiResponse.success("Left", Map.of("left", true)));
    }

    @PostMapping("/api/v1/me/organizations/{id}/transfer-ownership")
    @Operation(summary = "Transfer ownership to a member (OWNER only); caller becomes ADMIN")
    public ResponseEntity<ApiResponse<OrganizationDto>> transferOwnership(
            @PathVariable UUID id, @RequestBody TransferOwnershipRequest req,
            Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(
                service.transferOwnership(caller(a), id, req)));
    }

    @GetMapping("/api/v1/me/organizations/{id}/members")
    @Operation(summary = "Member roster (any member role)")
    public ResponseEntity<ApiResponse<List<MemberDto>>> members(
            @PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.listMembers(caller(a), id)));
    }

    @PatchMapping("/api/v1/me/organizations/{id}/members/{userId}")
    @Operation(summary = "Change a member's role (OWNER: anyone; ADMIN: below ADMIN only)")
    public ResponseEntity<ApiResponse<MemberDto>> updateMemberRole(
            @PathVariable UUID id, @PathVariable UUID userId,
            @RequestBody UpdateMemberRoleRequest req, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(
                service.updateMemberRole(caller(a), id, userId, req)));
    }

    @DeleteMapping("/api/v1/me/organizations/{id}/members/{userId}")
    @Operation(summary = "Remove a member (OWNER: anyone; ADMIN: below ADMIN only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> removeMember(
            @PathVariable UUID id, @PathVariable UUID userId, Authentication a) {
        service.removeMember(caller(a), id, userId);
        return ResponseEntity.ok(ApiResponse.success("Removed", Map.of("removed", true)));
    }

    @PostMapping("/api/v1/me/organizations/{id}/invites")
    @Operation(summary = "Invite an existing user by username or email (ADMIN+); "
            + "raw token returned once")
    public ResponseEntity<ApiResponse<CreatedInviteDto>> createInvite(
            @PathVariable UUID id, @RequestBody CreateInviteRequest req, Authentication a) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Invite created", service.createInvite(caller(a), id, req)));
    }

    @GetMapping("/api/v1/me/organizations/{id}/invites")
    @Operation(summary = "All invites for the organization (ADMIN+)")
    public ResponseEntity<ApiResponse<List<InviteDto>>> orgInvites(
            @PathVariable UUID id, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.listOrgInvites(caller(a), id)));
    }

    @DeleteMapping("/api/v1/me/organizations/{id}/invites/{inviteId}")
    @Operation(summary = "Revoke a pending invite (ADMIN+)")
    public ResponseEntity<ApiResponse<InviteDto>> revokeInvite(
            @PathVariable UUID id, @PathVariable UUID inviteId, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(
                "Revoked", service.revokeInvite(caller(a), id, inviteId)));
    }

    @GetMapping("/api/v1/me/organization-invites")
    @Operation(summary = "Invites addressed to the caller, all statuses, newest first")
    public ResponseEntity<ApiResponse<List<InviteDto>>> myInvites(Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(service.listMyInvites(caller(a))));
    }

    @PostMapping("/api/v1/me/organization-invites/{inviteId}/accept")
    @Operation(summary = "Accept an invite addressed to the caller")
    public ResponseEntity<ApiResponse<OrganizationDto>> accept(
            @PathVariable UUID inviteId, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(
                "Joined", service.acceptInvite(caller(a), inviteId)));
    }

    @PostMapping("/api/v1/me/organization-invites/accept-by-token")
    @Operation(summary = "Accept via the shared invite token (must be the invited user)")
    public ResponseEntity<ApiResponse<OrganizationDto>> acceptByToken(
            @RequestBody AcceptInviteByTokenRequest req, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success("Joined",
                service.acceptInviteByToken(caller(a), req != null ? req.token() : null)));
    }

    @PostMapping("/api/v1/me/organization-invites/{inviteId}/decline")
    @Operation(summary = "Decline an invite addressed to the caller")
    public ResponseEntity<ApiResponse<InviteDto>> decline(
            @PathVariable UUID inviteId, Authentication a) {
        return ResponseEntity.ok(ApiResponse.success(
                "Declined", service.declineInvite(caller(a), inviteId)));
    }

    @GetMapping("/api/v1/public/org/{slug}")
    @Operation(summary = "Public organization page (PUBLIC orgs only; PRIVATE is 404)")
    public ResponseEntity<ApiResponse<PublicOrganizationDto>> publicOrg(
            @PathVariable String slug) {
        return ResponseEntity.ok(ApiResponse.success(service.getPublic(slug)));
    }
}
