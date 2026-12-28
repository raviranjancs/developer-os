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
 * Activity Phase 1: GitHub GraphQL contributionsCollection is the
 * first-choice heatmap (server-side token); absent/invalid token
 * falls back to the labelled jogruber calendar, then public events.
 * Numbers are never fabricated.
 */
class GitHubGraphQlHeatmapTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private static final class ScriptedHttp implements StatsHttpClient {
        final List<String> getUrls = new ArrayList<>();
        final List<String> postUrls = new ArrayList<>();
        final List<String> postBodies = new ArrayList<>();
        final List<Map<String, String>> postHeaders = new ArrayList<>();
        BiFunction<String, Map<String, String>, Result> getHandler =
                (url, headers) -> Result.failed(0, "request failed");
        BiFunction<String, Map<String, String>, Result> postHandler =
                (url, headers) -> Result.failed(0, "request failed");

        @Override
        public Optional<String> get(String url, Map<String, String> headers) {
            return Optional.ofNullable(getDetailed(url, headers).body());
        }

        @Override
        public Result getDetailed(String url, Map<String, String> headers) {
            getUrls.add(url);
            return getHandler.apply(url, headers == null ? Map.of() : headers);
        }

        @Override
        public Optional<String> postJson(String url, String jsonBody,
                                         Map<String, String> headers) {
            return Optional.ofNullable(postJsonDetailed(url, jsonBody, headers).body());
        }

        @Override
        public Result postJsonDetailed(String url, String jsonBody,
                                       Map<String, String> headers) {
            postUrls.add(url);
            postBodies.add(jsonBody);
            postHeaders.add(headers == null ? Map.of() : Map.copyOf(headers));
            return postHandler.apply(url, headers == null ? Map.of() : headers);
        }
    }

    private static final String PROFILE = """
            {"login":"alice-dev","html_url":"https://github.com/alice-dev",
             "public_repos":2,"followers":10,"following":5}
            """;
    private static final String GRAPHQL = """
            {"data":{"user":{"contributionsCollection":{"contributionCalendar":{
              "totalContributions":12,
              "weeks":[
                {"contributionDays":[
                  {"date":"2026-12-20","contributionCount":0,
                   "contributionLevel":"NONE","color":"#ebedf0","weekday":0},
                  {"date":"2026-12-21","contributionCount":3,
                   "contributionLevel":"SECOND_QUARTILE","color":"#40c463","weekday":1}]},
                {"contributionDays":[
                  {"date":"2026-12-27","contributionCount":9,
                   "contributionLevel":"FOURTH_QUARTILE","color":"#216e39","weekday":0}]}
              ]}}}}}
            """;
    private static final String JOGRUBER = """
            {"total":{"lastYear":9},
             "contributions":[{"date":"2026-12-27","count":9,"level":4}]}
            """;

    private ScriptedHttp restOk() {
        ScriptedHttp http = new ScriptedHttp();
        http.getHandler = (url, headers) -> {
            if (url.contains("jogruber")) return StatsHttpClient.Result.ok(200, JOGRUBER);
            if (url.contains("/repos") || url.contains("/events")) {
                return StatsHttpClient.Result.ok(200, "[]");
            }
            return StatsHttpClient.Result.ok(200, PROFILE);
        };
        return http;
    }

    @Test
    void graphqlCalendarParsedWithWeeksLevelsColorsAndTotal() {
        ScriptedHttp http = restOk();
        http.postHandler = (url, headers) -> StatsHttpClient.Result.ok(200, GRAPHQL);
        var outcome = new GitHubStatsFetcher(http, mapper, "server-token")
                .fetchDetailed("alice-dev");
        JsonNode out = outcome.payload().orElseThrow();
        assertEquals("github-graphql", out.path("heatmapSource").asText());
        assertEquals("contributions", out.path("heatmapLabel").asText());
        assertEquals(12, out.path("totalContributions").asLong());
        assertEquals(3, out.path("heatmap").size());
        assertEquals(2, out.path("heatmapWeeks").size());
        JsonNode day = out.path("heatmapWeeks").path(0).path(1);
        assertEquals("2026-12-21", day.path("date").asText());
        assertEquals(3, day.path("count").asInt());
        assertEquals(2, day.path("level").asInt());
        assertEquals("#40c463", day.path("color").asText());
        assertEquals(1, day.path("weekday").asInt());
        assertEquals(4, out.path("heatmapWeeks").path(1).path(0).path("level").asInt());
        // Server-side token + contributionsCollection query, login variable.
        assertEquals(List.of(GitHubStatsFetcher.GRAPHQL_URL), http.postUrls);
        assertEquals("Bearer server-token",
                http.postHeaders.get(0).get("Authorization"));
        assertTrue(http.postBodies.get(0).contains("contributionsCollection"));
        assertTrue(http.postBodies.get(0).contains("alice-dev"));
        assertNull(outcome.detail(), "full success must not be partial");
    }

    @Test
    void invalidTokenFallsBackToLabelledJogruberCalendar() {
        ScriptedHttp http = restOk();
        http.postHandler = (url, headers) -> StatsHttpClient.Result.failed(401,
                "HTTP 401, credentials rejected");
        var outcome = new GitHubStatsFetcher(http, mapper, "bad-token")
                .fetchDetailed("alice-dev");
        JsonNode out = outcome.payload().orElseThrow();
        assertEquals("github-contributions-api.jogruber.de",
                out.path("heatmapSource").asText());
        assertEquals(9, out.path("totalContributions").asLong());
        assertEquals(1, out.path("heatmap").size());
        assertEquals(0, out.path("heatmapWeeks").size());
    }

    @Test
    void graphqlErrorsArrayFallsBackInsteadOfFakeZeros() {
        ScriptedHttp http = restOk();
        http.postHandler = (url, headers) -> StatsHttpClient.Result.ok(200,
                "{\"data\":{\"user\":null},\"errors\":[{\"message\":"
                        + "\"Could not resolve to a User\"}]}");
        JsonNode out = new GitHubStatsFetcher(http, mapper, "server-token")
                .fetchDetailed("alice-dev").payload().orElseThrow();
        assertEquals("github-contributions-api.jogruber.de",
                out.path("heatmapSource").asText());
        assertEquals(9, out.path("totalContributions").asLong());
    }

    @Test
    void noTokenSkipsGraphqlEntirely() {
        ScriptedHttp http = restOk();
        JsonNode out = new GitHubStatsFetcher(http, mapper, "")
                .fetchDetailed("alice-dev").payload().orElseThrow();
        assertTrue(http.postUrls.isEmpty(), "GraphQL needs auth: do not call it");
        assertEquals("github-contributions-api.jogruber.de",
                out.path("heatmapSource").asText());
    }

    @Test
    void contributionLevelMapping() {
        assertEquals(0, GitHubStatsFetcher.contributionLevel("NONE"));
        assertEquals(1, GitHubStatsFetcher.contributionLevel("FIRST_QUARTILE"));
        assertEquals(2, GitHubStatsFetcher.contributionLevel("SECOND_QUARTILE"));
        assertEquals(3, GitHubStatsFetcher.contributionLevel("THIRD_QUARTILE"));
        assertEquals(4, GitHubStatsFetcher.contributionLevel("FOURTH_QUARTILE"));
        assertEquals(0, GitHubStatsFetcher.contributionLevel("WHATEVER"));
        assertEquals(0, GitHubStatsFetcher.contributionLevel(null));
    }
}
