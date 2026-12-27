package com.raviranjan.os.controller;

import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.me.MeAccountDto;
import com.raviranjan.os.dto.me.MeAccountUpdateRequest;
import com.raviranjan.os.dto.me.MeAchievementDto;
import com.raviranjan.os.dto.me.MeCertificationDto;
import com.raviranjan.os.dto.me.MeEducationDto;
import com.raviranjan.os.dto.me.MeExperienceDto;
import com.raviranjan.os.dto.me.MeSkillDto;
import com.raviranjan.os.dto.me.MeSocialLinkDto;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.MeContentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
 * Phase 3 dashboard content API, sharing the /api/v1/me base path with
 * MeController (profile + projects; no overlapping routes). Owner is
 * derived from the JWT principal only; ROLE_USER is enforced in
 * SecurityConfig. Cross-user ids return 404. PUT is a full replacement
 * of editable fields.
 */
@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "My Dashboard", description = "Owner-scoped account summary and content")
public class MeContentController {

    private final MeContentService meContentService;

    public MeContentController(MeContentService meContentService) {
        this.meContentService = meContentService;
    }

    @GetMapping
    @Operation(summary = "Account summary: identity, roles, completion, counts")
    public ResponseEntity<ApiResponse<MeAccountDto>> getAccount(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.getAccountSummary(ownerId(authentication))));
    }

    @PatchMapping
    @Operation(summary = "Update own display name")
    public ResponseEntity<ApiResponse<MeAccountDto>> updateAccount(
            @Valid @RequestBody MeAccountUpdateRequest request, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Display name updated",
                meContentService.updateDisplayName(ownerId(authentication), request)));
    }

    @GetMapping("/experiences")
    @Operation(summary = "List own experiences")
    public ResponseEntity<ApiResponse<List<MeExperienceDto>>> listExperiences(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.listExperiences(ownerId(authentication))));
    }

    @PostMapping("/experiences")
    @Operation(summary = "Create own experience")
    public ResponseEntity<ApiResponse<MeExperienceDto>> createExperience(
            @Valid @RequestBody MeExperienceDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Experience created",
                        meContentService.createExperience(ownerId(authentication), dto)));
    }

    @GetMapping("/experiences/{id}")
    @Operation(summary = "Get own experience by id")
    public ResponseEntity<ApiResponse<MeExperienceDto>> getExperience(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.getExperience(ownerId(authentication), id)));
    }

    @PutMapping("/experiences/{id}")
    @Operation(summary = "Update own experience (full replacement)")
    public ResponseEntity<ApiResponse<MeExperienceDto>> updateExperience(
            @PathVariable UUID id, @Valid @RequestBody MeExperienceDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.updateExperience(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/experiences/{id}")
    @Operation(summary = "Delete own experience")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteExperience(
            @PathVariable UUID id, Authentication authentication) {
        meContentService.deleteExperience(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Experience deleted", Map.of("deleted", true)));
    }

    @GetMapping("/education")
    @Operation(summary = "List own education")
    public ResponseEntity<ApiResponse<List<MeEducationDto>>> listEducation(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.listEducation(ownerId(authentication))));
    }

    @PostMapping("/education")
    @Operation(summary = "Create own education")
    public ResponseEntity<ApiResponse<MeEducationDto>> createEducation(
            @Valid @RequestBody MeEducationDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Education created",
                        meContentService.createEducation(ownerId(authentication), dto)));
    }

    @GetMapping("/education/{id}")
    @Operation(summary = "Get own education by id")
    public ResponseEntity<ApiResponse<MeEducationDto>> getEducation(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.getEducation(ownerId(authentication), id)));
    }

    @PutMapping("/education/{id}")
    @Operation(summary = "Update own education (full replacement)")
    public ResponseEntity<ApiResponse<MeEducationDto>> updateEducation(
            @PathVariable UUID id, @Valid @RequestBody MeEducationDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.updateEducation(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/education/{id}")
    @Operation(summary = "Delete own education")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteEducation(
            @PathVariable UUID id, Authentication authentication) {
        meContentService.deleteEducation(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Education deleted", Map.of("deleted", true)));
    }

    @GetMapping("/skills")
    @Operation(summary = "List own skills")
    public ResponseEntity<ApiResponse<List<MeSkillDto>>> listSkills(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.listSkills(ownerId(authentication))));
    }

    @PostMapping("/skills")
    @Operation(summary = "Create own skill")
    public ResponseEntity<ApiResponse<MeSkillDto>> createSkill(
            @Valid @RequestBody MeSkillDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Skill created",
                        meContentService.createSkill(ownerId(authentication), dto)));
    }

    @GetMapping("/skills/{id}")
    @Operation(summary = "Get own skill by id")
    public ResponseEntity<ApiResponse<MeSkillDto>> getSkill(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.getSkill(ownerId(authentication), id)));
    }

    @PutMapping("/skills/{id}")
    @Operation(summary = "Update own skill (full replacement)")
    public ResponseEntity<ApiResponse<MeSkillDto>> updateSkill(
            @PathVariable UUID id, @Valid @RequestBody MeSkillDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.updateSkill(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/skills/{id}")
    @Operation(summary = "Delete own skill")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteSkill(
            @PathVariable UUID id, Authentication authentication) {
        meContentService.deleteSkill(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Skill deleted", Map.of("deleted", true)));
    }

    @GetMapping("/achievements")
    @Operation(summary = "List own achievements")
    public ResponseEntity<ApiResponse<List<MeAchievementDto>>> listAchievements(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.listAchievements(ownerId(authentication))));
    }

    @PostMapping("/achievements")
    @Operation(summary = "Create own achievement")
    public ResponseEntity<ApiResponse<MeAchievementDto>> createAchievement(
            @Valid @RequestBody MeAchievementDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Achievement created",
                        meContentService.createAchievement(ownerId(authentication), dto)));
    }

    @GetMapping("/achievements/{id}")
    @Operation(summary = "Get own achievement by id")
    public ResponseEntity<ApiResponse<MeAchievementDto>> getAchievement(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.getAchievement(ownerId(authentication), id)));
    }

    @PutMapping("/achievements/{id}")
    @Operation(summary = "Update own achievement (full replacement)")
    public ResponseEntity<ApiResponse<MeAchievementDto>> updateAchievement(
            @PathVariable UUID id, @Valid @RequestBody MeAchievementDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.updateAchievement(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/achievements/{id}")
    @Operation(summary = "Delete own achievement")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteAchievement(
            @PathVariable UUID id, Authentication authentication) {
        meContentService.deleteAchievement(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Achievement deleted", Map.of("deleted", true)));
    }

    @GetMapping("/certifications")
    @Operation(summary = "List own certifications")
    public ResponseEntity<ApiResponse<List<MeCertificationDto>>> listCertifications(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.listCertifications(ownerId(authentication))));
    }

    @PostMapping("/certifications")
    @Operation(summary = "Create own certification")
    public ResponseEntity<ApiResponse<MeCertificationDto>> createCertification(
            @Valid @RequestBody MeCertificationDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Certification created",
                        meContentService.createCertification(ownerId(authentication), dto)));
    }

    @GetMapping("/certifications/{id}")
    @Operation(summary = "Get own certification by id")
    public ResponseEntity<ApiResponse<MeCertificationDto>> getCertification(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.getCertification(ownerId(authentication), id)));
    }

    @PutMapping("/certifications/{id}")
    @Operation(summary = "Update own certification (full replacement)")
    public ResponseEntity<ApiResponse<MeCertificationDto>> updateCertification(
            @PathVariable UUID id, @Valid @RequestBody MeCertificationDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.updateCertification(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/certifications/{id}")
    @Operation(summary = "Delete own certification")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteCertification(
            @PathVariable UUID id, Authentication authentication) {
        meContentService.deleteCertification(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Certification deleted", Map.of("deleted", true)));
    }

    @GetMapping("/social-links")
    @Operation(summary = "List own social-links")
    public ResponseEntity<ApiResponse<List<MeSocialLinkDto>>> listSocialLinks(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.listSocialLinks(ownerId(authentication))));
    }

    @PostMapping("/social-links")
    @Operation(summary = "Create own social link")
    public ResponseEntity<ApiResponse<MeSocialLinkDto>> createSocialLink(
            @Valid @RequestBody MeSocialLinkDto dto, Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Social link created",
                        meContentService.createSocialLink(ownerId(authentication), dto)));
    }

    @GetMapping("/social-links/{id}")
    @Operation(summary = "Get own social link by id")
    public ResponseEntity<ApiResponse<MeSocialLinkDto>> getSocialLink(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.getSocialLink(ownerId(authentication), id)));
    }

    @PutMapping("/social-links/{id}")
    @Operation(summary = "Update own social link (full replacement)")
    public ResponseEntity<ApiResponse<MeSocialLinkDto>> updateSocialLink(
            @PathVariable UUID id, @Valid @RequestBody MeSocialLinkDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                meContentService.updateSocialLink(ownerId(authentication), id, dto)));
    }

    @DeleteMapping("/social-links/{id}")
    @Operation(summary = "Delete own social link")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteSocialLink(
            @PathVariable UUID id, Authentication authentication) {
        meContentService.deleteSocialLink(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Social link deleted", Map.of("deleted", true)));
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
