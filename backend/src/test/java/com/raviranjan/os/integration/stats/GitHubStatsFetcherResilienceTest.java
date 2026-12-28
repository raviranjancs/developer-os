package com.raviranjan.os.integration.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Phase 25: GitHub sync must not be all-or-nothing. Live failure was
 * a generic error for a valid user — one failed endpoint (rate
 * limit, bad platform token, timeout) hid the whole card.
 */
class GitHubStatsFetcherResilienceTest {

    private final ObjectMapper mapper = new ObjectMapper();

    /** Scripted detailed HTTP; records every request's headers. */
    private static final class ScriptedHttp implements StatsHttpClient {
        final List<Map<String, String>> seenHeaders = new ArrayList<>();
        final List<String> seenUrls = new ArrayList<>();
        BiFunction<String, Map<String, String>, Result> handler =
                (url, headers) -> Result.failed(0, "request failed");

        @Override
        public Optional<String> get(String url, Map<String, String> headers) {
            return Optional.ofNullable(getDetailed(url, headers).body());
        }

        @Override
        public Result getDetailed(String url, Map<String, String> headers) {
            seenUrls.add(url);
            seenHeaders.add(headers == null ? Map.of() : Map.copyOf(headers));
            return handler.apply(url, headers == null ? Map.of() : headers);
        }

        @Override
        public Optional<String> postJson(String url, String jsonBody,
                                         Map<String, String> headers) {
            return Optional.empty();
        }
    }

    private static final String PROFILE = """
            {"login":"alice-dev","html_url":"https://github.com/alice-dev",
             "avatar_url":"https://avatars.example/a.png",
             "public_repos":2,"followers":10,"following":5}
            """;
    private static final String REPOS = """
            [{"name":"api","full_name":"alice-dev/api","language":"Java",
              "stargazers_count":7,"forks_count":1,
              "html_url":"https://github.com/alice-dev/api",
              "owner":{"login":"alice-dev","avatar_url":"https://avatars.example/a.png"}}]
            """;
    private static final String EVENTS = """
            [{"type":"PushEvent","repo":{"name":"alice-dev/api"},
              "payload":{"size":2},"created_at":"2026-12-27T10:00:00Z",
              "actor":{"login":"alice-dev","avatar_url":"https://avatars.example/a.png"}}]
            """;

    private ScriptedHttp happyHttp() {
        ScriptedHttp http = new ScriptedHttp();
        http.handler = (url, headers) -> {
            if (url.contains("/repos")) return StatsHttpClient.Result.ok(200, REPOS);
            if (url.contains("/events")) return StatsHttpClient.Result.ok(200, EVENTS);
            if (url.contains("jogruber")) return StatsHttpClient.Result.failed(503, "HTTP 503");
            return StatsHttpClient.Result.ok(200, PROFILE);
        };
        return http;
    }

    @Test
    void badPlatformTokenRetriesUnauthenticatedAndSucceeds() {
        ScriptedHttp http = happyHttp();
        var happy = http.handler;
        http.handler = (url, headers) -> headers.containsKey("Authorization")
                ? StatsHttpClient.Result.failed(401, "HTTP 401, credentials rejected")
                : happy.apply(url, headers);
        var outcome = new GitHubStatsFetcher(http, mapper, "bad-token")
                .fetchDetailed("alice-dev");
        JsonNode out = outcome.payload().orElseThrow();
        assertEquals(2, out.path("publicRepos").asInt());
        assertEquals(7, out.path("totalStars").asLong());
        assertTrue(http.seenHeaders.stream()
                        .anyMatch(h -> !h.containsKey("Authorization")),
                "must retry without the rejected token");
    }

    @Test
    void profileRateLimitedButReposAndEventsStillBuildCard() {
        ScriptedHttp http = happyHttp();
        var happy = http.handler;
        http.handler = (url, headers) -> url.endsWith("/users/alice-dev")
                ? StatsHttpClient.Result.failed(403,
                        "HTTP 403, rate limit remaining 0, resets 2026-12-28T09:00:00Z")
                : happy.apply(url, headers);
        var outcome = new GitHubStatsFetcher(http, mapper, "")
                .fetchDetailed("alice-dev");
        JsonNode out = outcome.payload().orElseThrow();
        assertEquals("alice-dev", out.path("username").asText());
        assertTrue(out.path("publicRepos").isNull(),
                "unknown count must stay null, never invented as 0");
        assertTrue(out.path("followers").isNull());
        assertEquals(7, out.path("totalStars").asLong());
        assertEquals(1, out.path("recent").size());
        assertEquals("public activity", out.path("heatmapLabel").asText(),
                "heatmap falls back to public events when contributions API fails");
        assertNotNull(outcome.detail());
        assertTrue(outcome.detail().contains("profile: HTTP 403"),
                outcome.detail());
    }

    @Test
    void contributionsOnlyStillYieldsHeatmapCard() {
        ScriptedHttp http = new ScriptedHttp();
        http.handler = (url, headers) -> url.contains("jogruber")
                ? StatsHttpClient.Result.ok(200, """
                        {"total":{"lastYear":9},
                         "contributions":[{"date":"2026-12-27","count":9,"level":4}]}
                        """)
                : StatsHttpClient.Result.failed(403, "HTTP 403, rate limit remaining 0");
        var outcome = new GitHubStatsFetcher(http, mapper, "")
                .fetchDetailed("alice-dev");
        JsonNode out = outcome.payload().orElseThrow();
        assertEquals(9, out.path("totalContributions").asLong());
        assertEquals(1, out.path("heatmap").size());
        assertTrue(out.path("publicRepos").isNull());
    }

    @Test
    void totalFailureSurfacesSpecificDetail() {
        ScriptedHttp http = new ScriptedHttp();
        http.handler = (url, headers) -> StatsHttpClient.Result.failed(403,
                "HTTP 403, rate limit remaining 0, resets 2026-12-28T09:00:00Z");
        var outcome = new GitHubStatsFetcher(http, mapper, "")
                .fetchDetailed("alice-dev");
        assertTrue(outcome.payload().isEmpty());
        assertNotNull(outcome.detail());
        assertTrue(outcome.detail().contains("rate limit remaining 0"), outcome.detail());
        assertTrue(outcome.detail().contains("profile:"), outcome.detail());
    }

    @Test
    void unknownUserDetailSaysNotFound() {
        ScriptedHttp http = new ScriptedHttp();
        http.handler = (url, headers) ->
                StatsHttpClient.Result.failed(404, "HTTP 404, not found");
        var outcome = new GitHubStatsFetcher(http, mapper, "")
                .fetchDetailed("ghost-user");
        assertTrue(outcome.payload().isEmpty());
        assertTrue(outcome.detail().contains("not found"), outcome.detail());
    }

    @Test
    void usernameNormalizationAcceptsHandleAndUrl() {
        assertEquals("alice-dev", GitHubStatsFetcher.normalizeUsername("@alice-dev"));
        assertEquals("alice-dev",
                GitHubStatsFetcher.normalizeUsername("https://github.com/alice-dev/"));
        assertEquals("alice-dev", GitHubStatsFetcher.normalizeUsername(" alice-dev "));
    }
}
