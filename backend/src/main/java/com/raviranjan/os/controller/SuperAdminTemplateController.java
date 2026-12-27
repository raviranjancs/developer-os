package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.template.TemplateDtos.AdminTemplateRequest;
import com.raviranjan.os.dto.template.TemplateDtos.PublishTemplateRequest;
import com.raviranjan.os.dto.template.TemplateDtos.TemplateDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.TemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Super-admin template registry management (Phase 5). SUPER_ADMIN only:
 * enforced by the SecurityConfig matcher on /api/v1/super-admin/** and
 * re-checked here as defence in depth. A regular USER gets 403,
 * unauthenticated 401. Every mutation is audit-logged in the service.
 */
@RestController
@RequestMapping("/api/v1/super-admin/templates")
@Tag(name = "Super Admin Templates", description = "Template registry management (SUPER_ADMIN)")
public class SuperAdminTemplateController {

    private final TemplateService templateService;

    public SuperAdminTemplateController(TemplateService templateService) {
        this.templateService = templateService;
    }

    @GetMapping
    @Operation(summary = "All templates, any status")
    public ResponseEntity<ApiResponse<List<TemplateDto>>> list(Authentication authentication) {
        requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success(templateService.listAllForAdmin()));
    }

    @PostMapping
    @Operation(summary = "Create a template (starts DRAFT)")
    public ResponseEntity<ApiResponse<TemplateDto>> create(
            @RequestBody AdminTemplateRequest request, Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(
                "Template created", templateService.createForAdmin(principal, request)));
    }

    @PutMapping("/{key}")
    @Operation(summary = "Update template metadata (key immutable)")
    public ResponseEntity<ApiResponse<TemplateDto>> update(
            @PathVariable String key, @RequestBody AdminTemplateRequest request,
            Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success("Template updated",
                templateService.updateForAdmin(principal, key, request)));
    }

    @PostMapping("/{key}/publish")
    @Operation(summary = "Publish/re-publish (creates/bumps template_versions row)")
    public ResponseEntity<ApiResponse<TemplateDto>> publish(
            @PathVariable String key,
            @RequestBody(required = false) PublishTemplateRequest request,
            Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success("Template published",
                templateService.publishForAdmin(principal, key,
                        request != null ? request.changelog() : null)));
    }

    @PostMapping("/{key}/unpublish")
    @Operation(summary = "Unpublish back to DRAFT")
    public ResponseEntity<ApiResponse<TemplateDto>> unpublish(
            @PathVariable String key, Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success("Template unpublished",
                templateService.unpublishForAdmin(principal, key)));
    }

    @PostMapping("/{key}/archive")
    @Operation(summary = "Archive (hidden from public/selection; publish falls back)")
    public ResponseEntity<ApiResponse<TemplateDto>> archive(
            @PathVariable String key, Authentication authentication) {
        String principal = requireSuperAdmin(authentication);
        return ResponseEntity.ok(ApiResponse.success("Template archived",
                templateService.archiveForAdmin(principal, key)));
    }

    private String requireSuperAdmin(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && principal.isAdmin()
                && principal.getAuthorities().stream()
                        .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority()))) {
            return principal.getUsername();
        }
        throw new AccessDeniedException("Super-admin access required");
    }
}
