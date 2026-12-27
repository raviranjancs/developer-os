package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.MeAnalyticsDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.AnalyticsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Owner portfolio analytics (Phase 8). Owner is derived from the JWT
 * principal only; ROLE_USER is enforced in SecurityConfig.
 */
@RestController
@RequestMapping("/api/v1/me/analytics")
@Tag(name = "My Analytics", description = "Owner-scoped portfolio view analytics")
public class MeAnalyticsController {

    private final AnalyticsService analyticsService;

    public MeAnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping
    @Operation(summary = "Own portfolio views/uniques/referrers for the last N days (1-365, default 30)")
    public ResponseEntity<ApiResponse<MeAnalyticsDto>> myAnalytics(
            @RequestParam(defaultValue = "30") int days, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                analyticsService.myAnalytics(ownerId(authentication), days)));
    }

    private UUID ownerId(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && !principal.isAdmin()) {
            return principal.getId();
        }
        throw new AccessDeniedException("User access required");
    }
}
