package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.me.MeArticleDto;
import com.raviranjan.os.dto.me.MeDsaNoteDto;
import com.raviranjan.os.dto.me.MeDsaProblemDto;
import com.raviranjan.os.dto.me.MeIntegrationDto;
import com.raviranjan.os.dto.me.MeLabDto;
import com.raviranjan.os.dto.me.MeResearchDto;
import com.raviranjan.os.dto.me.MeStoryDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.MeModulesService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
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

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Phase 10 dashboard modules API, sharing the /api/v1/me base path with
 * MeController / MeContentController (no overlapping routes): articles,
 * lab, research, DSA problems + notes, contribution stories and
 * GitHub/LeetCode/GFG integrations. Owner is derived from the JWT
 * principal only; ROLE_USER is enforced in SecurityConfig. Cross-user
 * ids return 404. PUT is a full replacement of editable fields.
 */
@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "My Modules", description = "Owner-scoped articles, lab, research, DSA, stories, integrations")
public class MeModulesController {

    private final MeModulesService meModulesService;

    public MeModulesController(MeModulesService meModulesService) {
        this.meModulesService = meModulesService;
    }

    @GetMapping("/articles")
    @Operation(summary = "List own articles")
    public ResponseEntity<ApiResponse<List<MeArticleDto>>> listArticles(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.listArticles(ownerId(authentication))));
    }

    @PostMapping("/articles")
    @Operation(summary = "Create own article")
    public ResponseEntity<ApiResponse<MeArticleDto>> createArticles(
            @Valid @RequestBody MeArticleDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Created",
                        meModulesService.createArticle(ownerId(authentication), dto)));
    }

    @GetMapping("/articles/{id}")
    @Operation(summary = "Get own article by id")
    public ResponseEntity<ApiResponse<MeArticleDto>> getArticles(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.getArticle(ownerId(authentication), id)));
    }

    @PutMapping("/articles/{id}")
    @Operation(summary = "Update own article (full replacement)")
    public ResponseEntity<ApiResponse<MeArticleDto>> updateArticles(
            @PathVariable UUID id, @Valid @RequestBody MeArticleDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.updateArticle(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/articles/{id}")
    @Operation(summary = "Delete own article")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteArticles(
            @PathVariable UUID id, Authentication authentication) {
        meModulesService.deleteArticle(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Deleted", Map.of("deleted", true)));
    }

    @GetMapping("/lab")
    @Operation(summary = "List own lab")
    public ResponseEntity<ApiResponse<List<MeLabDto>>> listLab(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.listLab(ownerId(authentication))));
    }

    @PostMapping("/lab")
    @Operation(summary = "Create own lab experiment")
    public ResponseEntity<ApiResponse<MeLabDto>> createLab(
            @Valid @RequestBody MeLabDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Created",
                        meModulesService.createLab(ownerId(authentication), dto)));
    }

    @GetMapping("/lab/{id}")
    @Operation(summary = "Get own lab experiment by id")
    public ResponseEntity<ApiResponse<MeLabDto>> getLab(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.getLab(ownerId(authentication), id)));
    }

    @PutMapping("/lab/{id}")
    @Operation(summary = "Update own lab experiment (full replacement)")
    public ResponseEntity<ApiResponse<MeLabDto>> updateLab(
            @PathVariable UUID id, @Valid @RequestBody MeLabDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.updateLab(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/lab/{id}")
    @Operation(summary = "Delete own lab experiment")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteLab(
            @PathVariable UUID id, Authentication authentication) {
        meModulesService.deleteLab(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Deleted", Map.of("deleted", true)));
    }

    @GetMapping("/research")
    @Operation(summary = "List own research")
    public ResponseEntity<ApiResponse<List<MeResearchDto>>> listResearch(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.listResearch(ownerId(authentication))));
    }

    @PostMapping("/research")
    @Operation(summary = "Create own research")
    public ResponseEntity<ApiResponse<MeResearchDto>> createResearch(
            @Valid @RequestBody MeResearchDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Created",
                        meModulesService.createResearch(ownerId(authentication), dto)));
    }

    @GetMapping("/research/{id}")
    @Operation(summary = "Get own research by id")
    public ResponseEntity<ApiResponse<MeResearchDto>> getResearch(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.getResearch(ownerId(authentication), id)));
    }

    @PutMapping("/research/{id}")
    @Operation(summary = "Update own research (full replacement)")
    public ResponseEntity<ApiResponse<MeResearchDto>> updateResearch(
            @PathVariable UUID id, @Valid @RequestBody MeResearchDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.updateResearch(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/research/{id}")
    @Operation(summary = "Delete own research")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteResearch(
            @PathVariable UUID id, Authentication authentication) {
        meModulesService.deleteResearch(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Deleted", Map.of("deleted", true)));
    }

    @GetMapping("/dsa-problems")
    @Operation(summary = "List own dsa-problems")
    public ResponseEntity<ApiResponse<List<MeDsaProblemDto>>> listDsaProblems(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.listDsaProblems(ownerId(authentication))));
    }

    @PostMapping("/dsa-problems")
    @Operation(summary = "Create own DSA problem")
    public ResponseEntity<ApiResponse<MeDsaProblemDto>> createDsaProblems(
            @Valid @RequestBody MeDsaProblemDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Created",
                        meModulesService.createDsaProblem(ownerId(authentication), dto)));
    }

    @GetMapping("/dsa-problems/{id}")
    @Operation(summary = "Get own DSA problem by id")
    public ResponseEntity<ApiResponse<MeDsaProblemDto>> getDsaProblems(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.getDsaProblem(ownerId(authentication), id)));
    }

    @PutMapping("/dsa-problems/{id}")
    @Operation(summary = "Update own DSA problem (full replacement)")
    public ResponseEntity<ApiResponse<MeDsaProblemDto>> updateDsaProblems(
            @PathVariable UUID id, @Valid @RequestBody MeDsaProblemDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.updateDsaProblem(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/dsa-problems/{id}")
    @Operation(summary = "Delete own DSA problem")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteDsaProblems(
            @PathVariable UUID id, Authentication authentication) {
        meModulesService.deleteDsaProblem(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Deleted", Map.of("deleted", true)));
    }

    @GetMapping("/dsa-notes")
    @Operation(summary = "List own dsa-notes")
    public ResponseEntity<ApiResponse<List<MeDsaNoteDto>>> listDsaNotes(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.listDsaNotes(ownerId(authentication))));
    }

    @PostMapping("/dsa-notes")
    @Operation(summary = "Create own DSA note")
    public ResponseEntity<ApiResponse<MeDsaNoteDto>> createDsaNotes(
            @Valid @RequestBody MeDsaNoteDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Created",
                        meModulesService.createDsaNote(ownerId(authentication), dto)));
    }

    @GetMapping("/dsa-notes/{id}")
    @Operation(summary = "Get own DSA note by id")
    public ResponseEntity<ApiResponse<MeDsaNoteDto>> getDsaNotes(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.getDsaNote(ownerId(authentication), id)));
    }

    @PutMapping("/dsa-notes/{id}")
    @Operation(summary = "Update own DSA note (full replacement)")
    public ResponseEntity<ApiResponse<MeDsaNoteDto>> updateDsaNotes(
            @PathVariable UUID id, @Valid @RequestBody MeDsaNoteDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.updateDsaNote(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/dsa-notes/{id}")
    @Operation(summary = "Delete own DSA note")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteDsaNotes(
            @PathVariable UUID id, Authentication authentication) {
        meModulesService.deleteDsaNote(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Deleted", Map.of("deleted", true)));
    }

    @GetMapping("/stories")
    @Operation(summary = "List own stories")
    public ResponseEntity<ApiResponse<List<MeStoryDto>>> listStories(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.listStories(ownerId(authentication))));
    }

    @PostMapping("/stories")
    @Operation(summary = "Create own story")
    public ResponseEntity<ApiResponse<MeStoryDto>> createStories(
            @Valid @RequestBody MeStoryDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Created",
                        meModulesService.createStory(ownerId(authentication), dto)));
    }

    @GetMapping("/stories/{id}")
    @Operation(summary = "Get own story by id")
    public ResponseEntity<ApiResponse<MeStoryDto>> getStories(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.getStory(ownerId(authentication), id)));
    }

    @PutMapping("/stories/{id}")
    @Operation(summary = "Update own story (full replacement)")
    public ResponseEntity<ApiResponse<MeStoryDto>> updateStories(
            @PathVariable UUID id, @Valid @RequestBody MeStoryDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.updateStory(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/stories/{id}")
    @Operation(summary = "Delete own story")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteStories(
            @PathVariable UUID id, Authentication authentication) {
        meModulesService.deleteStory(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Deleted", Map.of("deleted", true)));
    }

    @GetMapping("/integrations")
    @Operation(summary = "List own GitHub/LeetCode/GFG integrations (no credentials)")
    public ResponseEntity<ApiResponse<List<MeIntegrationDto>>> listIntegrations(
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meModulesService.listIntegrations(ownerId(authentication))));
    }

    @PutMapping("/integrations/{provider}")
    @Operation(summary = "Create or update own integration for GITHUB, LEETCODE or GFG")
    public ResponseEntity<ApiResponse<MeIntegrationDto>> upsertIntegration(
            @PathVariable String provider,
            @Valid @RequestBody MeIntegrationDto.UpsertRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Integration saved",
                meModulesService.upsertIntegration(ownerId(authentication), provider, request)));
    }

    @DeleteMapping("/integrations/{provider}")
    @Operation(summary = "Delete own integration for GITHUB, LEETCODE or GFG")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteIntegration(
            @PathVariable String provider, Authentication authentication) {
        meModulesService.deleteIntegration(ownerId(authentication), provider);
        return ResponseEntity.ok(ApiResponse.success("Integration deleted",
                Map.of("deleted", true)));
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
