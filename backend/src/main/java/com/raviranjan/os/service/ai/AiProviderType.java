package com.raviranjan.os.service.ai;

import com.raviranjan.os.exception.BadRequestException;

import java.util.Locale;

/**
 * BYOK provider selection (Phase 20). Stored on the owner's
 * AiConfiguration row; the API key itself lives encrypted in
 * user_ai_keys. CUSTOM means any OpenAI-compatible endpoint
 * (chat/completions) at a user-supplied https base URL.
 */
public enum AiProviderType {
    GEMINI("gemini-2.5-flash"),
    OPENAI("gpt-4o-mini"),
    ANTHROPIC("claude-3-5-haiku-latest"),
    OPENROUTER("openai/gpt-4o-mini"),
    CUSTOM(null);

    private final String defaultModel;

    AiProviderType(String defaultModel) {
        this.defaultModel = defaultModel;
    }

    public String defaultModel() {
        return defaultModel;
    }

    /** Case-insensitive parse; null/blank means GEMINI (legacy rows). */
    public static AiProviderType parse(String raw) {
        if (raw == null || raw.isBlank()) return GEMINI;
        try {
            return valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new BadRequestException(
                    "provider must be one of: GEMINI, OPENAI, ANTHROPIC, OPENROUTER, CUSTOM");
        }
    }

    /**
     * Model id validation. Gemini model ids go into the URL path, so they
     * stay strict; other providers allow vendor/model and model:variant
     * forms (OpenRouter, custom gateways). No whitespace or controls ever.
     */
    public static String validateModel(AiProviderType provider, String raw) {
        if (raw == null || raw.isBlank()) {
            if (provider == CUSTOM) {
                throw new BadRequestException("model is required for a CUSTOM provider");
            }
            return provider.defaultModel();
        }
        String model = raw.trim();
        boolean ok = provider == GEMINI
                ? model.matches("[A-Za-z0-9._-]{1,100}")
                : model.matches("[A-Za-z0-9._\\-/:]{1,100}")
                        && !model.startsWith("/") && !model.contains("..")
                        && !model.contains("//");
        if (!ok) {
            throw new BadRequestException("model must be a valid model id");
        }
        return model;
    }

    /** True when a stored model clearly belongs to another provider family. */
    static boolean modelLooksForeign(AiProviderType provider, String model) {
        if (model == null || model.isBlank()) return true;
        String m = model.trim().toLowerCase(Locale.ROOT);
        return switch (provider) {
            case GEMINI -> !m.startsWith("gemini");
            case OPENAI -> m.startsWith("gemini") || m.startsWith("claude");
            case ANTHROPIC -> m.startsWith("gemini") || m.startsWith("gpt");
            case OPENROUTER, CUSTOM -> false;
        };
    }
}
