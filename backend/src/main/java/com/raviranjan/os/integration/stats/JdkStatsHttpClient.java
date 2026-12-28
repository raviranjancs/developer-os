package com.raviranjan.os.integration.stats;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * JDK HttpClient implementation: short timeouts (a slow platform must
 * not stall a public page), a descriptive User-Agent, response-size
 * cap, and empty-on-any-failure semantics.
 *
 * <p>Phase 25: failures are logged at WARN with host/path/status
 * (never headers or credentials) and returned as a {@link Result}
 * detail so the owner sync response can name the real cause —
 * e.g. a GitHub 403 from the shared egress IP's unauthenticated
 * rate limit, or a 401 from an invalid platform token.
 */
@Component
public class JdkStatsHttpClient implements StatsHttpClient {

    private static final Logger log = LoggerFactory.getLogger(JdkStatsHttpClient.class);

    static final String USER_AGENT = "Shilp-Backend/1.0 (public portfolio stats)";
    private static final int MAX_BODY_CHARS = 3_000_000;

    private final HttpClient httpClient;

    public JdkStatsHttpClient() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Override
    public Optional<String> get(String url, Map<String, String> headers) {
        return Optional.ofNullable(getDetailed(url, headers).body());
    }

    @Override
    public Result getDetailed(String url, Map<String, String> headers) {
        return send(HttpRequest.newBuilder().GET(), url, headers, null);
    }

    @Override
    public Optional<String> postJson(String url, String jsonBody,
                                     Map<String, String> headers) {
        return Optional.ofNullable(postJsonDetailed(url, jsonBody, headers).body());
    }

    @Override
    public Result postJsonDetailed(String url, String jsonBody,
                                   Map<String, String> headers) {
        return send(HttpRequest.newBuilder()
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody)),
                url, headers, "application/json");
    }

    private Result send(HttpRequest.Builder builder, String url,
                        Map<String, String> headers, String contentType) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (Exception e) {
            return Result.failed(0, "invalid request URL");
        }
        try {
            builder.uri(uri)
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json");
            if (contentType != null) builder.header("Content-Type", contentType);
            if (headers != null) headers.forEach(builder::header);
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                String detail = describeFailure(status, response);
                log.warn("[stats] {} {} -> {} ({})",
                        uri.getHost(), uri.getPath(), status, detail);
                return Result.failed(status, detail);
            }
            String body = response.body();
            if (body == null || body.isBlank() || body.length() > MAX_BODY_CHARS) {
                log.warn("[stats] {} {} -> {} but unusable body ({} chars)",
                        uri.getHost(), uri.getPath(), status,
                        body == null ? 0 : body.length());
                return Result.failed(status, "empty or oversized response body");
            }
            return Result.ok(status, body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Result.failed(0, "request interrupted");
        } catch (HttpTimeoutException e) {
            log.warn("[stats] {} {} timed out", uri.getHost(), uri.getPath());
            return Result.failed(0, "request timed out");
        } catch (Exception e) {
            log.warn("[stats] {} {} fetch failed: {}",
                    uri.getHost(), uri.getPath(), e.getClass().getSimpleName());
            return Result.failed(0, "network error (" + e.getClass().getSimpleName() + ")");
        }
    }

    /** Short, credential-free reason, incl. GitHub rate-limit headers. */
    private static String describeFailure(int status, HttpResponse<String> response) {
        StringBuilder detail = new StringBuilder("HTTP ").append(status);
        response.headers().firstValue("x-ratelimit-remaining").ifPresent(remaining -> {
            detail.append(", rate limit remaining ").append(remaining);
            response.headers().firstValue("x-ratelimit-reset").ifPresent(reset -> {
                try {
                    detail.append(", resets ")
                            .append(Instant.ofEpochSecond(Long.parseLong(reset.trim())));
                } catch (NumberFormatException ignored) {
                    // Header not an epoch: omit rather than guess.
                }
            });
        });
        response.headers().firstValue("retry-after")
                .ifPresent(after -> detail.append(", retry after ").append(after).append("s"));
        if (status == 401) detail.append(", credentials rejected");
        if (status == 404) detail.append(", not found");
        return detail.toString();
    }
}
