package com.raviranjan.os.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.common.ApiResponse;
import com.raviranjan.os.dto.me.MePhase13Dtos.AiConfigDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.AuditLogDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.HomepageSectionDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.HomepageSectionUpdate;
import com.raviranjan.os.dto.me.MePhase13Dtos.NotificationDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.ReadAllDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.ResendVerificationDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.UnreadCountDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.UsernameChangeDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.UsernameChangeRequest;
import com.raviranjan.os.dto.me.MeProfileDto;
import com.raviranjan.os.dto.project.ChangelogDto;
import com.raviranjan.os.dto.project.DecisionDto;
import com.raviranjan.os.dto.project.MilestoneDto;
import com.raviranjan.os.dto.project.TaskDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.dto.ai.AiStudioDtos.TestRequest;
import com.raviranjan.os.dto.ai.AiStudioDtos.TestResultDto;
import com.raviranjan.os.service.AvatarService;
import com.raviranjan.os.service.MeAiAgentService;
import com.raviranjan.os.service.ai.ByokAiService;
import com.raviranjan.os.service.MeProjectSubresourcesService;
import com.raviranjan.os.dto.integration.IntegrationStatsDtos.IntegrationSyncResponse;
import com.raviranjan.os.service.IntegrationStatsService;
import com.raviranjan.os.service.MeService;
import com.raviranjan.os.service.MeSiteService;
import com.raviranjan.os.service.OwnerNotificationService;
import com.raviranjan.os.service.UserAccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Phase 13 full-clone functionality, owner-scoped under /api/v1/me
 * (ROLE_USER enforced in SecurityConfig; owner from the JWT only;
 * cross-user ids are 404): notifications, audit log, homepage
 * sections, site settings, per-user AI agent config, avatar upload,
 * account actions, project sub-resources and integration sync.
 */
@RestController
@RequestMapping("/api/v1/me")
@Tag(name = "My Phase 13", description = "Notifications, audit, site, AI agent, avatar, account, project sub-resources")
public class MePhase13Controller {

    private final OwnerNotificationService notificationService;
    private final MeSiteService siteService;
    private final MeAiAgentService aiAgentService;
    private final MeService meService;
    private final UserAccountService userAccountService;
    private final MeProjectSubresourcesService subresourcesService;
    private final IntegrationStatsService integrationStatsService;
    private final ObjectMapper objectMapper;
    private final ByokAiService byokAiService;
    private final AvatarService avatarService;

    public MePhase13Controller(OwnerNotificationService notificationService,
                               MeSiteService siteService,
                               MeAiAgentService aiAgentService,
                               MeService meService,
                               UserAccountService userAccountService,
                               MeProjectSubresourcesService subresourcesService,
                               IntegrationStatsService integrationStatsService,
                               ObjectMapper objectMapper,
                               ByokAiService byokAiService,
                               AvatarService avatarService) {
        this.notificationService = notificationService;
        this.siteService = siteService;
        this.aiAgentService = aiAgentService;
        this.meService = meService;
        this.userAccountService = userAccountService;
        this.subresourcesService = subresourcesService;
        this.integrationStatsService = integrationStatsService;
        this.objectMapper = objectMapper;
        this.byokAiService = byokAiService;
        this.avatarService = avatarService;
    }

    // ------------------------------------------------------------ notifications

    @GetMapping("/notifications")
    @Operation(summary = "List own notifications, newest first")
    public ResponseEntity<ApiResponse<List<NotificationDto>>> listNotifications(
            @RequestParam(required = false, defaultValue = "false") boolean unreadOnly,
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                notificationService.list(ownerId(authentication), unreadOnly)));
    }

    @GetMapping("/notifications/unread-count")
    @Operation(summary = "Own unread notification count")
    public ResponseEntity<ApiResponse<UnreadCountDto>> unreadCount(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                new UnreadCountDto(notificationService.unreadCount(ownerId(authentication)))));
    }

    @PostMapping("/notifications/{id}/read")
    @Operation(summary = "Mark own notification as read")
    public ResponseEntity<ApiResponse<NotificationDto>> markRead(
            @PathVariable UUID id, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                notificationService.markRead(ownerId(authentication), id)));
    }

    @PostMapping("/notifications/read-all")
    @Operation(summary = "Mark all own notifications as read")
    public ResponseEntity<ApiResponse<ReadAllDto>> markAllRead(Authentication authentication) {
        long updated = notificationService.markAllRead(ownerId(authentication));
        return ResponseEntity.ok(ApiResponse.success(new ReadAllDto(updated, 0)));
    }

    @DeleteMapping("/notifications/{id}")
    @Operation(summary = "Delete own notification")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteNotification(
            @PathVariable UUID id, Authentication authentication) {
        notificationService.delete(ownerId(authentication), id);
        return ResponseEntity.ok(ApiResponse.success("Notification deleted",
                Map.of("deleted", true)));
    }

    // ------------------------------------------------------------ audit log

    @GetMapping("/audit-logs")
    @Operation(summary = "Own audit log entries, newest first (max 50)")
    public ResponseEntity<ApiResponse<List<AuditLogDto>>> auditLogs(Authentication authentication) {
        UserPrincipal principal = principal(authentication);
        return ResponseEntity.ok(ApiResponse.success(
                notificationService.auditLogs(principal.getId(), principal.getUsername())));
    }

    // ------------------------------------------------------------ homepage sections

    @GetMapping("/homepage-sections")
    @Operation(summary = "Own homepage sections (defaults seeded on first access)")
    public ResponseEntity<ApiResponse<List<HomepageSectionDto>>> homepageSections(
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                siteService.listSections(ownerId(authentication))));
    }

    @PutMapping("/homepage-sections")
    @Operation(summary = "Update own homepage sections (array or {sections:[...]})")
    public ResponseEntity<ApiResponse<List<HomepageSectionDto>>> updateHomepageSections(
            @RequestBody JsonNode body, Authentication authentication) {
        JsonNode array = body != null && body.isObject() && body.has("sections")
                ? body.get("sections") : body;
        if (array == null || !array.isArray()) {
            throw new BadRequestException(
                    "Body must be an array of sections or {\"sections\": [...]}");
        }
        List<HomepageSectionUpdate> updates = objectMapper.convertValue(array,
                new TypeReference<List<HomepageSectionUpdate>>() {});
        return ResponseEntity.ok(ApiResponse.success(
                siteService.updateSections(ownerId(authentication), updates)));
    }

    // ------------------------------------------------------------ site settings

    @GetMapping("/site-settings")
    @Operation(summary = "Own site settings (theme, accent, siteTitle, siteDescription)")
    public ResponseEntity<ApiResponse<Map<String, String>>> siteSettings(
            Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                siteService.getSettings(ownerId(authentication))));
    }

    @PutMapping("/site-settings")
    @Operation(summary = "Update own site settings (key-value map)")
    public ResponseEntity<ApiResponse<Map<String, String>>> updateSiteSettings(
            @RequestBody JsonNode body, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                siteService.updateSettings(ownerId(authentication), parseSettings(body))));
    }

    /** Accept a plain map, {"settings": {...}}, or [{key,value}, ...]. */
    private Map<String, String> parseSettings(JsonNode body) {
        Map<String, String> settings = new LinkedHashMap<>();
        if (body == null || body.isNull()) {
            throw new BadRequestException("Settings body is required");
        }
        if (body.isArray()) {
            for (JsonNode item : body) {
                String key = item.hasNonNull("key") ? item.get("key").asText()
                        : item.hasNonNull("settingKey") ? item.get("settingKey").asText() : null;
                String value = item.hasNonNull("value") ? item.get("value").asText()
                        : item.hasNonNull("settingValue") ? item.get("settingValue").asText() : null;
                if (key != null) settings.put(key, value);
            }
            return settings;
        }
        JsonNode map = body.isObject() && body.has("settings") && body.get("settings").isObject()
                ? body.get("settings") : body;
        if (!map.isObject()) {
            throw new BadRequestException("Body must be a key-value object of settings");
        }
        map.fields().forEachRemaining(e -> settings.put(e.getKey(),
                e.getValue() == null || e.getValue().isNull() ? null : e.getValue().asText()));
        return settings;
    }

    // ------------------------------------------------------------ AI agent config

    @GetMapping("/ai-config")
    @Operation(summary = "Own AI agent configuration")
    public ResponseEntity<ApiResponse<AiConfigDto>> aiConfig(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success(
                aiAgentService.getConfig(ownerId(authentication))));
    }

    @PutMapping("/ai-config")
    @Operation(summary = "Update own AI agent configuration")
    public ResponseEntity<ApiResponse<AiConfigDto>> updateAiConfig(
            @Valid @RequestBody AiConfigDto dto, Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("AI config saved",
                aiAgentService.updateConfig(ownerId(authentication), dto)));
    }

    @PostMapping("/ai-config/test")
    @Operation(summary = "Test provider/model/baseUrl with typed or stored key (not saved)")
    public ResponseEntity<ApiResponse<TestResultDto>> testAiConfig(
            @RequestBody(required = false) TestRequest request,
            Authentication authentication) {
        var result = byokAiService.testConnection(ownerId(authentication),
                request != null ? request.provider() : null,
                request != null ? request.model() : null,
                request != null ? request.baseUrl() : null,
                request != null ? request.apiKey() : null);
        return ResponseEntity.ok(ApiResponse.success(new TestResultDto(
                result.ok(), result.ok(), result.ok(), result.message(),
                result.provider(), result.model(), result.latencyMs())));
    }

    // ------------------------------------------------------------ avatar

    @PostMapping(value = "/profile/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload own avatar image (jpeg/png/webp, max 2MB)")
    public ResponseEntity<ApiResponse<MeProfileDto>> uploadAvatar(
            @RequestParam("file") MultipartFile file, Authentication authentication) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("Avatar file is required (form field 'file')");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("Could not read the uploaded avatar file");
        }
        return ResponseEntity.ok(ApiResponse.success("Avatar updated",
                meService.uploadAvatar(ownerId(authentication), bytes, file.getContentType())));
    }

    @GetMapping("/profile/avatar")
    @Operation(summary = "Own avatar image bytes")
    public ResponseEntity<byte[]> ownAvatar(Authentication authentication,
            @org.springframework.web.bind.annotation.RequestHeader(
                    value = org.springframework.http.HttpHeaders.IF_NONE_MATCH,
                    required = false) String ifNoneMatch) {
        return PublicAvatarController.imageResponse(
                avatarService.byOwnerId(ownerId(authentication)), ifNoneMatch);
    }

    @DeleteMapping("/profile/avatar")
    @Operation(summary = "Remove own avatar")
    public ResponseEntity<ApiResponse<MeProfileDto>> deleteAvatar(Authentication authentication) {
        return ResponseEntity.ok(ApiResponse.success("Avatar removed",
                meService.deleteAvatar(ownerId(authentication))));
    }

    // ------------------------------------------------------------ account

    @PostMapping("/account/resend-verification")
    @Operation(summary = "Resend own email verification link")
    public ResponseEntity<ApiResponse<ResendVerificationDto>> resendVerification(
            Authentication authentication) {
        UUID ownerId = ownerId(authentication);
        boolean sent = userAccountService.resendVerification(ownerId);
        ResendVerificationDto dto = sent
                ? new ResendVerificationDto(false, true,
                        "A new verification link has been sent to your email.")
                : new ResendVerificationDto(true, false,
                        "Your email is already verified.");
        return ResponseEntity.ok(ApiResponse.success(dto));
    }

    @org.springframework.transaction.annotation.Transactional
    @PutMapping("/account/username")
    @Operation(summary = "Change own username (public URL moves to /u/{newUsername})")
    public ResponseEntity<ApiResponse<UsernameChangeDto>> changeUsername(
            @Valid @RequestBody UsernameChangeRequest request, Authentication authentication) {
        UUID ownerId = ownerId(authentication);
        String previous = userAccountService.changeUsername(ownerId, request.username());
        String username = request.username().trim().toLowerCase(java.util.Locale.ROOT);
        notificationService.audit(ownerId, username, "UPDATE", "Username", previous);
        notificationService.notifyOwner(ownerId, "Username changed",
                "Your public page is now at /u/" + username
                        + ". Republish your portfolio so the published page "
                        + "shows the new username.",
                "INFO", "MEDIUM", "ACCOUNT", "/u/" + username);
        return ResponseEntity.ok(ApiResponse.success("Username updated",
                new UsernameChangeDto(username, previous, "/u/" + username,
                        "Your public URL is now /u/" + username
                                + ". Republish your portfolio so the published "
                                + "page shows the new username; the old URL "
                                + "stops working shortly.")));
    }

    // ------------------------------------------------------------ project sub-resources

    @GetMapping("/projects/{id}/milestones")
    public ResponseEntity<ApiResponse<List<MilestoneDto>>> milestones(
            @PathVariable UUID id, Authentication authentication) {
        return ok(subresourcesService.listMilestones(ownerId(authentication), id));
    }

    @PostMapping("/projects/{id}/milestones")
    public ResponseEntity<ApiResponse<MilestoneDto>> createMilestone(
            @PathVariable UUID id, @RequestBody MilestoneDto dto, Authentication authentication) {
        return created(subresourcesService.createMilestone(ownerId(authentication), id, dto));
    }

    @PutMapping("/projects/{id}/milestones/{itemId}")
    public ResponseEntity<ApiResponse<MilestoneDto>> updateMilestone(
            @PathVariable UUID id, @PathVariable UUID itemId,
            @RequestBody MilestoneDto dto, Authentication authentication) {
        return ok(subresourcesService.updateMilestone(ownerId(authentication), id, itemId, dto));
    }

    @DeleteMapping("/projects/{id}/milestones/{itemId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteMilestone(
            @PathVariable UUID id, @PathVariable UUID itemId, Authentication authentication) {
        subresourcesService.deleteMilestone(ownerId(authentication), id, itemId);
        return deleted();
    }

    @GetMapping("/projects/{id}/tasks")
    public ResponseEntity<ApiResponse<List<TaskDto>>> tasks(
            @PathVariable UUID id, Authentication authentication) {
        return ok(subresourcesService.listTasks(ownerId(authentication), id));
    }

    @PostMapping("/projects/{id}/tasks")
    public ResponseEntity<ApiResponse<TaskDto>> createTask(
            @PathVariable UUID id, @RequestBody TaskDto dto, Authentication authentication) {
        return created(subresourcesService.createTask(ownerId(authentication), id, dto));
    }

    @PutMapping("/projects/{id}/tasks/{itemId}")
    public ResponseEntity<ApiResponse<TaskDto>> updateTask(
            @PathVariable UUID id, @PathVariable UUID itemId,
            @RequestBody TaskDto dto, Authentication authentication) {
        return ok(subresourcesService.updateTask(ownerId(authentication), id, itemId, dto));
    }

    @DeleteMapping("/projects/{id}/tasks/{itemId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteTask(
            @PathVariable UUID id, @PathVariable UUID itemId, Authentication authentication) {
        subresourcesService.deleteTask(ownerId(authentication), id, itemId);
        return deleted();
    }

    @GetMapping("/projects/{id}/decisions")
    public ResponseEntity<ApiResponse<List<DecisionDto>>> decisions(
            @PathVariable UUID id, Authentication authentication) {
        return ok(subresourcesService.listDecisions(ownerId(authentication), id));
    }

    @PostMapping("/projects/{id}/decisions")
    public ResponseEntity<ApiResponse<DecisionDto>> createDecision(
            @PathVariable UUID id, @RequestBody DecisionDto dto, Authentication authentication) {
        return created(subresourcesService.createDecision(ownerId(authentication), id, dto));
    }

    @PutMapping("/projects/{id}/decisions/{itemId}")
    public ResponseEntity<ApiResponse<DecisionDto>> updateDecision(
            @PathVariable UUID id, @PathVariable UUID itemId,
            @RequestBody DecisionDto dto, Authentication authentication) {
        return ok(subresourcesService.updateDecision(ownerId(authentication), id, itemId, dto));
    }

    @DeleteMapping("/projects/{id}/decisions/{itemId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteDecision(
            @PathVariable UUID id, @PathVariable UUID itemId, Authentication authentication) {
        subresourcesService.deleteDecision(ownerId(authentication), id, itemId);
        return deleted();
    }

    @GetMapping("/projects/{id}/changelog")
    public ResponseEntity<ApiResponse<List<ChangelogDto>>> changelog(
            @PathVariable UUID id, Authentication authentication) {
        return ok(subresourcesService.listChangelog(ownerId(authentication), id));
    }

    @PostMapping("/projects/{id}/changelog")
    public ResponseEntity<ApiResponse<ChangelogDto>> createChangelog(
            @PathVariable UUID id, @RequestBody ChangelogDto dto, Authentication authentication) {
        return created(subresourcesService.createChangelog(ownerId(authentication), id, dto));
    }

    @PutMapping("/projects/{id}/changelog/{itemId}")
    public ResponseEntity<ApiResponse<ChangelogDto>> updateChangelog(
            @PathVariable UUID id, @PathVariable UUID itemId,
            @RequestBody ChangelogDto dto, Authentication authentication) {
        return ok(subresourcesService.updateChangelog(ownerId(authentication), id, itemId, dto));
    }

    @DeleteMapping("/projects/{id}/changelog/{itemId}")
    public ResponseEntity<ApiResponse<Map<String, Object>>> deleteChangelog(
            @PathVariable UUID id, @PathVariable UUID itemId, Authentication authentication) {
        subresourcesService.deleteChangelog(ownerId(authentication), id, itemId);
        return deleted();
    }

    // ------------------------------------------------------------ integration sync

    @PostMapping("/integrations/{provider}/sync")
    @Operation(summary = "Sync own integration now (force-refresh own stats cache)")
    public ResponseEntity<ApiResponse<IntegrationSyncResponse>> syncIntegration(
            @PathVariable String provider, Authentication authentication) {
        // Owner-scoped force refresh (Phase 23): provider outcomes are
        // reported in-band (synced/stale), 400/404 only for an unknown
        // provider or an account the caller has not connected.
        IntegrationSyncResponse result = integrationStatsService.syncOwn(
                ownerId(authentication), provider);
        return ResponseEntity.ok(new ApiResponse<>(result.synced(),
                result.message(), result));
    }

    // ------------------------------------------------------------ helpers

    private <T> ResponseEntity<ApiResponse<T>> ok(T data) {
        return ResponseEntity.ok(ApiResponse.success(data));
    }

    private <T> ResponseEntity<ApiResponse<T>> created(T data) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Created", data));
    }

    private ResponseEntity<ApiResponse<Map<String, Object>>> deleted() {
        return ResponseEntity.ok(ApiResponse.success("Deleted", Map.of("deleted", true)));
    }

    private UUID ownerId(Authentication authentication) {
        return principal(authentication).getId();
    }

    private UserPrincipal principal(Authentication authentication) {
        if (authentication != null
                && authentication.getPrincipal() instanceof UserPrincipal principal
                && !principal.isAdmin()) {
            return principal;
        }
        // SecurityConfig already requires ROLE_USER; defence in depth.
        throw new AccessDeniedException("User access required");
    }
}
