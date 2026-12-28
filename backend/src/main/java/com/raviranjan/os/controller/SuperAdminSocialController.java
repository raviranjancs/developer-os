package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.social.SocialDtos.ModerationActionRequest;
import com.raviranjan.os.dto.social.SocialDtos.ReportDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.SocialModerationService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * Social Phase D moderation queue. SUPER_ADMIN only: SecurityConfig
 * matcher on /api/v1/super-admin/** plus re-check here, same pattern
 * as SuperAdminOverviewController.
 */
@RestController
@RequestMapping("/api/v1/super-admin/social/reports")
public class SuperAdminSocialController {
    private final SocialModerationService moderation;

    public SuperAdminSocialController(SocialModerationService moderation) {
        this.moderation = moderation;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ReportDto>>> queue(
            @RequestParam(defaultValue = "OPEN") String status, Authentication a) {
        requireSuperAdmin(a);
        return ResponseEntity.ok(ApiResponse.success(moderation.queue(status)));
    }

    @PostMapping("/{id}/action")
    public ResponseEntity<ApiResponse<ReportDto>> act(
            @PathVariable UUID id, @RequestBody ModerationActionRequest req,
            Authentication a) {
        UserPrincipal admin = requireSuperAdmin(a);
        return ResponseEntity.ok(ApiResponse.success(
            moderation.act(admin.getUsername(), id, req == null ? null : req.action())));
    }

    private UserPrincipal requireSuperAdmin(Authentication a) {
        if (a != null && a.getPrincipal() instanceof UserPrincipal p && p.isAdmin()
                && p.getAuthorities().stream()
                    .anyMatch(x -> "ROLE_SUPER_ADMIN".equals(x.getAuthority())))
            return p;
        throw new AccessDeniedException("Super-admin access required");
    }
}
