package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.entitlement.EntitlementDtos.MeEntitlementsDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.EntitlementService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * VEYRA Phase 5 central entitlements snapshot. Owner from the JWT
 * only; ROLE_USER enforced in SecurityConfig (/api/v1/me/**).
 */
@RestController
@RequestMapping("/api/v1/me/entitlements")
@Tag(name = "My Entitlements", description = "Plan, limits, usage and features from EntitlementService")
public class MeEntitlementsController {

    private final EntitlementService entitlementService;

    public MeEntitlementsController(EntitlementService entitlementService) {
        this.entitlementService = entitlementService;
    }

    @GetMapping
    @Operation(summary = "Own plan (FREE/PREMIUM), portfolio/AI limits, usage, "
            + "features and active template entitlements")
    public ResponseEntity<ApiResponse<MeEntitlementsDto>> entitlements(
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                entitlementService.snapshot(ownerId(authentication))));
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
