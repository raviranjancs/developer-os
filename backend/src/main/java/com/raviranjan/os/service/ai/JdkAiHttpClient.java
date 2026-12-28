package com.raviranjan.os.service.ai;

import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

/**
 * java.net.http implementation: redirects are never followed (3xx is
 * surfaced to the caller as a provider error), connect timeout 10s,
 * per-request timeout supplied by the caller, response body capped at
 * 1MB so a hostile CUSTOM endpoint cannot exhaust memory.
 */
@Component
public class JdkAiHttpClient implements AiHttpClient {

    static final int MAX_RESPONSE_BYTES = 1024 * 1024;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Override
    public AiHttpResponse post(URI uri, Map<String, String> headers, String jsonBody,
                               Duration timeout) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(timeout != null ? timeout : Duration.ofSeconds(45))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
        headers.forEach(builder::header);
        HttpResponse<InputStream> response = httpClient.send(builder.build(),
                HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = response.body()) {
            byte[] bytes = in.readNBytes(MAX_RESPONSE_BYTES + 1);
            if (bytes.length > MAX_RESPONSE_BYTES) {
                // Oversized provider body: treat as provider error upstream
                // by returning a synthetic 502 with no body content.
                return new AiHttpResponse(502, "");
            }
            return new AiHttpResponse(response.statusCode(),
                    new String(bytes, StandardCharsets.UTF_8));
        }
    }
}
