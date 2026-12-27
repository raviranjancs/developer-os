package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.me.MeProfileDto;
import com.raviranjan.os.dto.me.MeProjectDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.MeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * User-scoped dashboard API. Owner is derived from the JWT principal only;
 * ROLE_USER is enforced in SecurityConfig. Cross-user ids return 404.
 */
@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "My Dashboard", description = "Owner-scoped profile and projects")
public class MeController {

    private final MeService meService;

    public MeController(MeService meService) {
        this.meService = meService;
    }

    @GetMapping("/profile")
    @Operation(summary = "Get own profile (created on first access)")
    public ResponseEntity<ApiResponse<MeProfileDto>> getProfile(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(meService.getProfile(ownerId(authentication))));
    }

    @PutMapping("/profile")
    @Operation(summary = "Update own profile")
    public ResponseEntity<ApiResponse<MeProfileDto>> updateProfile(
            @Valid @RequestBody MeProfileDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(meService.updateProfile(ownerId(authentication), dto)));
    }

    @GetMapping("/projects")
    @Operation(summary = "List own projects")
    public ResponseEntity<ApiResponse<List<MeProjectDto>>> listProjects(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(meService.listProjects(ownerId(authentication))));
    }

    @PostMapping("/projects")
    @Operation(summary = "Create own project (draft)")
    public ResponseEntity<ApiResponse<MeProjectDto>> createProject(
            @Valid @RequestBody MeProjectDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Project created", meService.createProject(ownerId(authentication), dto)));
    }

    @GetMapping("/projects/{id}")
    @Operation(summary = "Get own project by id")
    public ResponseEntity<ApiResponse<MeProjectDto>> getProject(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(meService.getProject(ownerId(authentication), id)));
    }

    @PutMapping("/projects/{id}")
    @Operation(summary = "Update own project")
    public ResponseEntity<ApiResponse<MeProjectDto>> updateProject(
            @PathVariable UUID id, @Valid @RequestBody MeProjectDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(meService.updateProject(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/projects/{id}")
    @Operation(summary = "Delete own project (soft delete)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteProject(
            @PathVariable UUID id, Authentication authentication) {
        meService.deleteProject(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Project deleted", Map.of("deleted", true)));
    }

    private UUID ownerId(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && !principal.isAdmin()) {
            return principal.getId();
        }
        // SecurityConfig already requires ROLE_USER; this is defence in depth.
        throw new org.springframework.security.access.AccessDeniedException("User access required");
    }
}
