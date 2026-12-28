package com.raviranjan.os.integration.stats;

import java.util.Map;
import java.util.Optional;

/**
 * Minimal HTTP seam for the Phase 23 per-user stats fetchers, so
 * parsing can be unit-tested with fixture bodies and no network.
 * Implementations return empty on any non-2xx / IO failure: a failed
 * fetch hides that provider, it never fabricates numbers.
 *
 * <p>Phase 25: {@link #getDetailed} additionally surfaces the HTTP
 * status / transport error so a failed owner "Sync Now" can say
 * <em>why</em> (rate limit, bad platform token, unknown user, timeout)
 * instead of a generic "try again". The detail never contains
 * request headers or credentials.
 */
public interface StatsHttpClient {

    Optional<String> get(String url, Map<String, String> headers);

    Optional<String> postJson(String url, String jsonBody, Map<String, String> headers);

    /**
     * One HTTP attempt's outcome. {@code status} is the HTTP status,
     * or 0 when no response arrived (DNS/connect/timeout).
     * {@code body} is present only on a usable 2xx response.
     * {@code detail} is a short human-readable failure reason
     * (e.g. "HTTP 403, rate limit remaining 0"), null on success.
     */
    record Result(int status, String body, String detail) {
        public boolean ok() {
            return body != null;
        }

        static Result ok(int status, String body) {
            return new Result(status, body, null);
        }

        static Result failed(int status, String detail) {
            return new Result(status, null, detail);
        }
    }

    /** Detailed GET; default wraps {@link #get} for simple fakes. */
    default Result getDetailed(String url, Map<String, String> headers) {
        return get(url, headers)
                .map(body -> Result.ok(200, body))
                .orElseGet(() -> Result.failed(0, "request failed"));
    }

    /** Detailed JSON POST (GitHub GraphQL); default wraps {@link #postJson}. */
    default Result postJsonDetailed(String url, String jsonBody, Map<String, String> headers) {
        return postJson(url, jsonBody, headers)
                .map(body -> Result.ok(200, body))
                .orElseGet(() -> Result.failed(0, "request failed"));
    }
}
