package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.SuperAdminOverviewDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.SuperAdminOverviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Super-admin platform overview (Phase 8). SUPER_ADMIN only: enforced by
 * the SecurityConfig matcher on /api/v1/super-admin/** and re-checked here
 * as defence in depth. A regular USER gets 403, unauthenticated 401.
 */
@RestController
@RequestMapping("/api/v1/super-admin/overview")
@Tag(name = "Super Admin Overview", description = "Platform-wide counts (SUPER_ADMIN)")
public class SuperAdminOverviewController {

    private final SuperAdminOverviewService overviewService;

    public SuperAdminOverviewController(SuperAdminOverviewService overviewService) {
        this.overviewService = overviewService;
    }

    @GetMapping
    @Operation(summary = "Platform-wide user/portfolio/billing/AI counts")
    public ResponseEntity<ApiResponse<SuperAdminOverviewDto>> overview(Authentication authentication) {
        requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success(overviewService.overview()));
    }

    private void requireSuperAdmin(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && principal.isAdmin()
                && principal.getAuthorities().stream()
                        .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority()))) {
            return;
        }
        throw new AccessDeniedException("Super-admin access required");
    }
}
