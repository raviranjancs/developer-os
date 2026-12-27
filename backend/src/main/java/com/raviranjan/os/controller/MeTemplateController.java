package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.template.TemplateDtos.MeTemplateDto;
import com.raviranjan.os.dto.template.TemplateDtos.SelectTemplateRequest;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.TemplateService;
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
 * Owner template selection + theme (Phase 5). Owner is derived from the
 * JWT principal only; ROLE_USER is enforced in SecurityConfig
 * (/api/v1/me/**). Premium selection without entitlement is 403 with
 * code TEMPLATE_ENTITLEMENT_REQUIRED.
 */
@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "My Template", description = "Own Showcase template selection and theme")
public class MeTemplateController {

    private final TemplateService templateService;

    public MeTemplateController(TemplateService templateService) {
        this.templateService = templateService;
    }

    @GetMapping("/template")
    @Operation(summary = "Own selected template (auto-default showcase-default) + themeOptions")
    public ResponseEntity<ApiResponse<MeTemplateDto>> getTemplate(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                templateService.getMeTemplate(ownerId(authentication))));
    }

    @PutMapping("/template")
    @Operation(summary = "Select a published template + theme; premium without entitlement = 403")
    public ResponseEntity<ApiResponse<MeTemplateDto>> selectTemplate(
            @RequestBody SelectTemplateRequest request, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Template selected",
                templateService.selectTemplate(ownerId(authentication), request)));
    }

    private UUID ownerId(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && !principal.isAdmin()) {
            return principal.getId();
        }
        // SecurityConfig already requires ROLE_USER; this is defence in depth.
        throw new AccessDeniedException("User access required");
    }
}
