package com.raviranjan.os.integration.stats;

import java.util.Map;
import java.util.Optional;

/**
 * Minimal HTTP seam for the Phase 23 per-user stats fetchers, so
 * parsing can be unit-tested with fixture bodies and no network.
 * Implementations return empty on any non-2xx / IO failure: a failed
 * fetch hides that provider, it never fabricates numbers.
 */
public interface StatsHttpClient {

    Optional<String> get(String url, Map<String, String> headers);

    Optional<String> postJson(String url, String jsonBody, Map<String, String> headers);
}
