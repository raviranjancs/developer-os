package com.raviranjan.os.exception;

import org.springframework.http.HttpStatus;

/**
 * AI Studio failure with a stable machine-readable code (Phase 7), e.g.
 * AI_NOT_CONFIGURED (503), AI_LIMIT_REACHED (429), AI_PROVIDER_ERROR (502).
 * Messages never contain API keys or provider response bodies.
 * Rendered by GlobalExceptionHandler.
 */
public class AiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public AiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }

    public static AiException notConfigured() {
        return new AiException(HttpStatus.SERVICE_UNAVAILABLE, "AI_NOT_CONFIGURED",
                "AI is not configured on this deployment yet. Add your own Gemini API key to use AI Studio.");
    }

    public static AiException limitReached(String message) {
        return new AiException(HttpStatus.TOO_MANY_REQUESTS, "AI_LIMIT_REACHED", message);
    }

    public static AiException providerError() {
        return new AiException(HttpStatus.BAD_GATEWAY, "AI_PROVIDER_ERROR",
                "The AI provider could not complete this request. Please try again.");
    }
}
