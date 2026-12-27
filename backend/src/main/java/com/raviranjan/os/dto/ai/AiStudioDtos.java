package com.raviranjan.os.dto.ai;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;
import java.util.UUID;

/** AI Studio API payloads (Phase 7). The raw BYOK key is write-only. */
public final class AiStudioDtos {

    private AiStudioDtos() {}

    public record UsageDto(boolean configured, String provider, boolean byokConfigured,
                           String byokMasked, String plan, long usedToday, long limitToday,
                           long usedThisMonth, long limitThisMonth, List<String> features) {}

    public record KeyRequest(String apiKey) {}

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
