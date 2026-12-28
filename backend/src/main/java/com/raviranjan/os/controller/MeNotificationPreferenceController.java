package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.notification.NotificationPreferenceDtos.PreferencesDto;
import com.raviranjan.os.dto.notification.NotificationPreferenceDtos.UpdatePreferencesRequest;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.NotificationPreferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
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
 * VEYRA Phase 5 notification preferences (/api/v1/me/**, ROLE_USER in
 * SecurityConfig; owner from the JWT only).
 */
@RestController
@RequestMapping("/api/v1/me/notification-preferences")
@Tag(name = "My Notification Preferences",
        description = "Per-category in-app/email notification switches")
public class MeNotificationPreferenceController {

    private final NotificationPreferenceService preferenceService;

    public MeNotificationPreferenceController(
            NotificationPreferenceService preferenceService) {
        this.preferenceService = preferenceService;
    }

    @GetMapping
    @Operation(summary = "Own notification preferences (all categories, defaults merged; "
            + "emailDeliveryConfigured reports real mail-provider state)")
    public ResponseEntity<ApiResponse<PreferencesDto>> preferences(
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                preferenceService.preferences(ownerId(authentication))));
    }

    @PutMapping
    @Operation(summary = "Update own notification preferences (subset; null flag = unchanged)")
    public ResponseEntity<ApiResponse<PreferencesDto>> update(
            @RequestBody UpdatePreferencesRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Notification preferences updated",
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
