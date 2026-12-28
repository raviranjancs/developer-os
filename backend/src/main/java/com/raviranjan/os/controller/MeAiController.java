package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.ai.AiStudioDtos.ApplyRequest;
import com.raviranjan.os.dto.ai.AiStudioDtos.GenerateRequest;
import com.raviranjan.os.dto.ai.AiStudioDtos.GenerateResponse;
import com.raviranjan.os.dto.ai.AiStudioDtos.KeyRequest;
import com.raviranjan.os.dto.ai.AiStudioDtos.TestRequest;
import com.raviranjan.os.dto.ai.AiStudioDtos.TestResultDto;
import com.raviranjan.os.service.ai.ByokAiService;
import com.raviranjan.os.dto.ai.AiStudioDtos.UsageDto;
import com.raviranjan.os.dto.me.MeProfileDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.AiStudioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Owner AI Studio (Phase 7). Owner comes from the JWT principal only;
 * ROLE_USER is enforced in SecurityConfig (/api/v1/me/**). Generation
 * never writes content — only /apply does, for bio/headline.
 * See docs/AI_STUDIO.md.
 */
@RestController
@RequestMapping("/api/v1/me/ai")
@Tag(name = "My AI Studio", description = "AI writing help over own portfolio content")
public class MeAiController {

    private final AiStudioService aiStudioService;
    private final ByokAiService byokAiService;

    @org.springframework.beans.factory.annotation.Autowired
    public MeAiController(AiStudioService aiStudioService, ByokAiService byokAiService) {
        this.aiStudioService = aiStudioService;
        this.byokAiService = byokAiService;
    }

    /** Legacy constructor (pre-Phase-20 unit tests). */
    public MeAiController(AiStudioService aiStudioService) {
        this(aiStudioService, null);
    }

    @GetMapping("/usage")
    @Operation(summary = "AI configuration, BYOK state (masked), plan and quota usage")
    public ResponseEntity<ApiResponse<UsageDto>> usage(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                aiStudioService.usage(owner(authentication).getId())));
    }

    @PutMapping("/key")
    @Operation(summary = "Store own provider API key + provider/model/baseUrl (encrypted, returned only masked)")
    public ResponseEntity<ApiResponse<UsageDto>> putKey(
            @RequestBody KeyRequest request, Authentication authentication) {
        UserPrincipal principal = owner(authentication);
        return ResponseEntity.ok(ApiResponse.success("API key saved",
                aiStudioService.putKey(principal.getId(), principal.getUsername(), request)));
    }

    @DeleteMapping("/key")
    @Operation(summary = "Remove own provider API key")
    public ResponseEntity<ApiResponse<UsageDto>> deleteKey(Authentication authentication) {
        UserPrincipal principal = owner(authentication);
        return ResponseEntity.ok(ApiResponse.success("API key removed",
                aiStudioService.deleteKey(principal.getId(), principal.getUsername())));
    }

    @PostMapping("/test-connection")
    @Operation(summary = "Test provider/model/baseUrl with typed or stored key (not saved)")
    public ResponseEntity<ApiResponse<TestResultDto>> testConnection(
            @RequestBody(required = false) TestRequest request,
            Authentication authentication) {
        var result = byokAiService.testConnection(owner(authentication).getId(),
                request != null ? request.provider() : null,
                request != null ? request.model() : null,
                request != null ? request.baseUrl() : null,
                request != null ? request.apiKey() : null);
        return ResponseEntity.ok(ApiResponse.success(new TestResultDto(
                result.ok(), result.ok(), result.ok(), result.message(),
                result.provider(), result.model(), result.latencyMs())));
    }

    @PostMapping("/{feature}")
    @Operation(summary = "Generate suggestions: bio-writer|headline-generator|project-description|skill-suggestions|portfolio-review|seo-suggestions")
    public ResponseEntity<ApiResponse<GenerateResponse>> generate(
            @PathVariable String feature,
            @RequestBody(required = false) GenerateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                aiStudioService.generate(owner(authentication).getId(), feature, request)));
    }

    @PostMapping("/apply")
    @Operation(summary = "Apply a suggestion to profile bio or headline (audited)")
    public ResponseEntity<ApiResponse<MeProfileDto>> apply(
            @RequestBody ApplyRequest request, Authentication authentication) {
        UserPrincipal principal = owner(authentication);
        return ResponseEntity.ok(ApiResponse.success("Applied",
                aiStudioService.apply(principal.getId(), principal.getUsername(), request)));
    }

    private UserPrincipal owner(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && !principal.isAdmin()) {
            return principal;
        }
        throw new AccessDeniedException("User access required");
    }
}
