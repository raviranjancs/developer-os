package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.me.ResumePreferenceDtos.PreferenceDto;
import com.raviranjan.os.dto.me.ResumePreferenceDtos.UpdateRequest;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.ResumePreferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Phase 8A resume preferences (/api/v1/me/**, ROLE_USER in
 * SecurityConfig; owner from the JWT only). Portfolio selection via
 * the X-Portfolio-Id header (absent = default portfolio), like the
 * other /me content APIs.
 */
@RestController
@RequestMapping("/api/v1/me/resume-preferences")
@Tag(name = "My Resume Preferences",
        description = "Resume template, section order and hidden sections per portfolio")
public class MeResumePreferenceController {

    private final ResumePreferenceService preferenceService;

    public MeResumePreferenceController(ResumePreferenceService preferenceService) {
        this.preferenceService = preferenceService;
    }

    @GetMapping
    @Operation(summary = "Own resume preferences for the selected portfolio (defaults when unset)")
    public ResponseEntity<ApiResponse<PreferenceDto>> preferences(
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                preferenceService.get(ownerId(authentication))));
    }

    @PutMapping
    @Operation(summary = "Replace own resume preferences for the selected portfolio")
    public ResponseEntity<ApiResponse<PreferenceDto>> update(
            @Valid @RequestBody UpdateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Resume preferences updated",
                preferenceService.update(ownerId(authentication), request)));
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
