package com.raviranjan.os.service.ai;

/**
 * AI completion provider for AI Studio (Phase 7). Implementations must
 * never log or return API keys, and must surface failures as
 * AiException (503 AI_NOT_CONFIGURED / 502 AI_PROVIDER_ERROR).
 */
public interface AiProvider {

    String providerKey();

    String model();

    /** True when a platform key is configured via environment. */
    boolean platformConfigured();

    /**
     * Run one completion. {@code apiKeyOverride} is the user's decrypted
     * BYOK key, or null to use the platform key. Throws
     * AiException.notConfigured() when neither key exists.
     */
    AiCompletion complete(String apiKeyOverride, String systemPrompt, String userPrompt);

    /**
     * Completion with per-user generation options (Phase 13 AI agent
     * config). Null/blank model means the provider default; null
     * temperature/maxTokens mean provider defaults. The default
     * implementation ignores the options; GeminiProvider honours them.
     */
    default AiCompletion complete(String apiKeyOverride, String systemPrompt, String userPrompt,
                                  String modelOverride, Double temperature, Integer maxTokens) {
        return complete(apiKeyOverride, systemPrompt, userPrompt);
    }

    record AiCompletion(String text, int approxTokens) {}
}
