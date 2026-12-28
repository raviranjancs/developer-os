package com.raviranjan.os.domain.enums;

import java.util.Locale;
import java.util.Optional;

/**
 * Phase 23 Ask-AI reply language, sent by the client as
 * {@code "language": "en" | "hi" | "hinglish"} (absent = English).
 * Parsed in the service after the published-portfolio check so an
 * unpublished username stays a plain 404 even with a bad body; an
 * unrecognised value on a published portfolio is a 400.
 */
public enum AiReplyLanguage {

    EN("en", "Reply in English."),
    HI("hi", "Reply in Hindi, written in Devanagari script. "
            + "Keep proper nouns (names, project titles, technologies) as they are."),
    HINGLISH("hinglish", "Reply in Hinglish: Hindi written in Roman (Latin) script, "
            + "naturally mixed with English the way Indian developers speak "
            + "(for example: \"Unhone ek payment system banaya hai jo...\"). "
            + "Do not use Devanagari script.");

    private final String code;
    private final String promptInstruction;

    AiReplyLanguage(String code, String promptInstruction) {
        this.code = code;
        this.promptInstruction = promptInstruction;
    }

    public String code() {
        return code;
    }

    /** System-prompt line instructing the reply language. */
    public String promptInstruction() {
        return promptInstruction;
    }

    /** Null/blank = English; unknown value = empty (caller 400s). */
    public static Optional<AiReplyLanguage> parse(String raw) {
        if (raw == null || raw.isBlank()) return Optional.of(EN);
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "en", "english" -> Optional.of(EN);
            case "hi", "hindi" -> Optional.of(HI);
            case "hinglish" -> Optional.of(HINGLISH);
            default -> Optional.empty();
        };
    }
}
