package com.raviranjan.os.service.ai;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

/**
 * Minimal mockable HTTP abstraction for BYOK provider calls (Phase 20).
 * Tests substitute a fake; no live keys are ever needed. Implementations
 * must not follow redirects (a redirect could bounce a CUSTOM base URL
 * to a private address), must cap the response body size, and must never
 * log headers (they carry the API key) or bodies.
 */
public interface AiHttpClient {

    AiHttpResponse post(URI uri, Map<String, String> headers, String jsonBody,
                        Duration timeout) throws Exception;

    record AiHttpResponse(int status, String body) {}
}
