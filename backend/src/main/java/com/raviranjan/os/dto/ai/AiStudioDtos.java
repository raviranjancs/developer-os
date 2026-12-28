package com.raviranjan.os.dto.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;
import java.util.UUID;

/** AI Studio API payloads (Phase 7). The raw BYOK key is write-only. */
public final class AiStudioDtos {

    private AiStudioDtos() {}

    public record UsageDto(boolean configured, String provider, boolean byokConfigured,
                           String byokMasked, String plan, long usedToday, long limitToday,
                           long usedThisMonth, long limitThisMonth, List<String> features,
                           String model, String baseUrl, boolean platformConfigured) {}

    /**
     * PUT /api/v1/me/ai/key (Phase 20 BYOK). apiKey is write-only and may
     * be omitted for a settings-only update when a key is already stored.
     * provider: GEMINI|OPENAI|ANTHROPIC|OPENROUTER|CUSTOM; baseUrl only
     * for CUSTOM (https OpenAI-compatible, SSRF-checked).
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record KeyRequest(
            @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String apiKey,
            String provider, String model, String baseUrl) {
        public KeyRequest(String apiKey) {
            this(apiKey, null, null, null);
        }
    }

    /** POST /api/v1/me/ai-config/test (also /me/ai/test-connection). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TestRequest(String provider, String model, String baseUrl,
                              @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
                              String apiKey) {}

    public record TestResultDto(boolean ok, boolean success, boolean available,
                                String message, String provider, String model,
                                long latencyMs) {}

    public record GenerateRequest(UUID projectId, String tone, String instructions) {}

    public record Suggestion(String title, String text) {}

    public record UsageSummary(long usedToday, long limitToday, long usedThisMonth,
                               long limitThisMonth, boolean byok) {}

    public record ReviewCheck(String key, String label, boolean passed, String detail) {}

    public record Review(int score, List<ReviewCheck> checks) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record GenerateResponse(String feature, List<Suggestion> suggestions, String model,
                                   String provider, UsageSummary usage, Review review,
                                   Boolean configured) {}

    public record ApplyRequest(String field, String value) {}
}
