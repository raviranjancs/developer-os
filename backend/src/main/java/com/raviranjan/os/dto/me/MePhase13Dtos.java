package com.raviranjan.os.dto.me;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * Phase 13 owner-scoped payloads: notifications, audit log, homepage
 * sections, site settings, per-user AI agent config + public chat, and
 * account actions. No owner/user id fields anywhere: the owner always
 * comes from the JWT principal (or, for public chat, the username in
 * the path whose published snapshot grounds the answer).
 */
public final class MePhase13Dtos {

    private MePhase13Dtos() {}

    /** GET /api/v1/me/notifications item. */
    public record NotificationDto(
            UUID id,
            String title,
            String message,
            String level,
            String priority,
            String type,
            String actionUrl,
            boolean read,
            Instant createdAt
    ) {}

    /** GET /api/v1/me/notifications/unread-count */
    public record UnreadCountDto(long unreadCount) {}

    /** POST /api/v1/me/notifications/read-all */
    public record ReadAllDto(long updated, long unreadCount) {}

    /** GET /api/v1/me/audit-logs item (old/new state deliberately excluded). */
    public record AuditLogDto(
            UUID id,
            String principal,
            String action,
            String entityName,
            String entityId,
            Instant createdAt
    ) {}

    /** Homepage section view; sectionKey is the canonical key (HERO, PROJECTS, ...). */
    public record HomepageSectionDto(
            UUID id,
            String sectionKey,
            String title,
            String subtitle,
            int displayOrder,
            boolean visible
    ) {}

    /**
     * One item of PUT /api/v1/me/homepage-sections (a JSON array, or
     * {@code {"sections": [...]}}). Null fields keep their current value.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HomepageSectionUpdate(
            UUID id,
            @Size(max = 60) String sectionKey,
            @Size(max = 100) String title,
            @Size(max = 500) String subtitle,
            Integer displayOrder,
            Boolean visible
    ) {}

    /**
     * GET/PUT /api/v1/me/ai-config. {@code modelName}/{@code temperature}/
     * {@code maxTokens} are honoured by the Gemini provider call for the
     * public chat; a blank modelName means the platform GEMINI_MODEL.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AiConfigDto(
            Boolean enabled,
            @Size(max = 4000) String systemPrompt,
            @Size(max = 100) String modelName,
            Double temperature,
            Integer maxTokens,
            String provider,
            @Size(max = 100) String model,
            @Size(max = 500) String baseUrl,
            Boolean hasApiKey,
            Boolean keyConfigured,
            String apiKeyMasked,
            String maskedApiKey,
            Boolean platformConfigured,
            @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String apiKey,
            Boolean removeApiKey
    ) {
        /** Legacy 5-field constructor (pre-Phase-20 tests/callers). */
        public AiConfigDto(Boolean enabled, String systemPrompt, String modelName,
                           Double temperature, Integer maxTokens) {
            this(enabled, systemPrompt, modelName, temperature, maxTokens,
                    null, null, null, null, null, null, null, null, null, null);
        }
    }

    /**
     * POST /api/v1/public/u/{username}/ai/chat body. {@code language}
     * is "en" (default), "hi" or "hinglish" (Phase 23); it is parsed
     * to {@code AiReplyLanguage} in the service after the
     * published-portfolio check, so unpublished usernames stay 404
     * even with an invalid language value.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PublicAiChatRequest(
            @Size(max = 1000) String message,
            java.util.List<HistoryTurn> history,
            @Size(max = 20) String language
    ) {
        public PublicAiChatRequest(String message) {
            this(message, null, null);
        }

        public PublicAiChatRequest(String message, java.util.List<HistoryTurn> history) {
            this(message, history, null);
        }
    }

    /** One prior Ask-AI turn, sent by the client for follow-up questions. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HistoryTurn(
            @Size(max = 20) String role,
            @Size(max = 500) String content
    ) {}

    /**
     * Public chat answer. {@code available=false} is the honest
     * not-configured / disabled / provider-error response (HTTP 200);
     * an unpublished or unknown username is a plain 404 instead.
     */
    public record PublicAiChatResponse(
            boolean available,
            String answer
    ) {}

    /** PUT /api/v1/me/account/username body. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UsernameChangeRequest(
            @Size(max = 30) String username
    ) {}

    /** Username change result; publicUrl is the new /u/{username} path. */
    public record UsernameChangeDto(
            String username,
            String previousUsername,
            String publicUrl,
            String notice
    ) {}

    /** POST /api/v1/me/account/resend-verification result. */
    public record ResendVerificationDto(
            boolean emailVerified,
            boolean verificationSent,
            String notice
    ) {}
}
