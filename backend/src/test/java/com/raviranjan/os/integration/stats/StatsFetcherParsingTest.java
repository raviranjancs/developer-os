package com.raviranjan.os.integration.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/** Phase 23 fetcher parsing against fixture bodies (no network). */
class StatsFetcherParsingTest {

    private final ObjectMapper mapper = new ObjectMapper();

    /** Fake HTTP: first URL-substring match wins; unmatched = failure. */
    private static final class FakeHttp implements StatsHttpClient {
        final Map<String, String> bodies = new HashMap<>();
        String postBody;

        @Override
        public Optional<String> get(String url, Map<String, String> headers) {
            return bodies.entrySet().stream()
                    .filter(e -> url.contains(e.getKey()))
                    .max(java.util.Comparator.comparingInt(e -> e.getKey().length()))
                    .map(Map.Entry::getValue);
        }

        @Override
        public Optional<String> postJson(String url, String jsonBody,
                                         Map<String, String> headers) {
            return Optional.ofNullable(postBody);
        }
    }

    private FakeHttp githubHttp(boolean withContributions) {
        FakeHttp http = new FakeHttp();
        http.bodies.put("api.github.com/users/alice-dev/events", """
                [{"type":"PushEvent","repo":{"name":"alice-dev/api"},
                  "payload":{"size":3},"created_at":"2026-12-27T10:00:00Z"},
                 {"type":"PullRequestEvent","repo":{"name":"alice-dev/api"},
                  "payload":{"action":"opened","pull_request":{"html_url":"https://github.com/alice-dev/api/pull/1"}},
                  "created_at":"2026-12-26T10:00:00Z"}]
                """);
        http.bodies.put("api.github.com/users/alice-dev/repos", """
                [{"name":"api","full_name":"alice-dev/api","description":"API",
                  "language":"Java","stargazers_count":7,"forks_count":1,
                  "html_url":"https://github.com/alice-dev/api","pushed_at":"2026-12-27T10:00:00Z"},
                 {"name":"web","full_name":"alice-dev/web","description":null,
                  "language":"TypeScript","stargazers_count":3,"forks_count":0,
                  "html_url":"https://github.com/alice-dev/web","pushed_at":"2026-12-20T10:00:00Z"}]
                """);
        http.bodies.put("api.github.com/users/alice-dev", """
                {"login":"alice-dev","html_url":"https://github.com/alice-dev",
                 "name":"Alice","avatar_url":"https://avatars.example/a.png","bio":"Dev",
                 "public_repos":2,"followers":10,"following":5}
                """);
        if (withContributions) {
            http.bodies.put("github-contributions-api.jogruber.de", """
                    {"total":{"lastYear":42},
                     "contributions":[{"date":"2026-12-26","count":2,"level":1},
                                      {"date":"2026-12-27","count":5,"level":3}]}
                    """);
        }
        return http;
    }

    @Test
    void githubProfileReposStarsRecentAndContributionsHeatmap() {
        var fetcher = new GitHubStatsFetcher(githubHttp(true), mapper, "");
        JsonNode out = fetcher.fetch("alice-dev").orElseThrow();
        assertEquals("alice-dev", out.path("username").asText());
        assertEquals(2, out.path("publicRepos").asInt());
        assertEquals(10, out.path("totalStars").asLong());
        assertEquals("api", out.path("repositories").get(0).path("name").asText());
        assertEquals(2, out.path("recent").size());
        assertTrue(out.path("recent").get(0).path("title").asText().contains("Pushed 3 commits"));
        assertEquals("contributions", out.path("heatmapLabel").asText());
        assertEquals("github-contributions-api.jogruber.de",
                out.path("heatmapSource").asText());
        assertEquals(42, out.path("totalContributions").asLong());
        assertEquals(2, out.path("heatmap").size());
    }

    @Test
    void githubHeatmapFallsBackToLabelledPublicActivity() {
        var fetcher = new GitHubStatsFetcher(githubHttp(false), mapper, "");
        JsonNode out = fetcher.fetch("alice-dev").orElseThrow();
        assertEquals("public activity", out.path("heatmapLabel").asText());
        assertEquals("github-public-events", out.path("heatmapSource").asText());
        assertTrue(out.path("totalContributions").isNull(),
                "events fallback must not claim a contributions total");
        assertEquals(90, out.path("heatmap").size());
        long total = 0;
        for (JsonNode day : out.path("heatmap")) total += day.path("count").asLong();
        assertTrue(total <= 2, "only the two fixture events may be counted");
    }

    @Test
    void githubUnknownUserIsEmpty() {
        var fetcher = new GitHubStatsFetcher(new FakeHttp(), mapper, "");
        assertTrue(fetcher.fetch("ghost").isEmpty());
    }

    @Test
    void leetcodeSolvedRankingRecentAndCalendar() {
        FakeHttp http = new FakeHttp();
        http.postBody = """
                {"data":{"matchedUser":{"username":"alice_lc",
                  "submitStats":{"acSubmissionNum":[
                    {"difficulty":"All","count":120,"submissions":150},
                    {"difficulty":"Easy","count":60,"submissions":70},
                    {"difficulty":"Medium","count":50,"submissions":65},
                    {"difficulty":"Hard","count":10,"submissions":15}],
                   "totalSubmissionNum":[
                    {"difficulty":"All","count":130,"submissions":200}]},
                  "profile":{"ranking":12345,"reputation":9},
                  "userCalendar":{"streak":4,"totalActiveDays":80,
                    "submissionCalendar":"{\\"1766793600\\":3}"}},
                 "recentAcSubmissionList":[
                  {"id":"1","title":"Two Sum","titleSlug":"two-sum","timestamp":"1766793600"}]}}
                """;
        var fetcher = new LeetCodeStatsFetcher(http, mapper);
        JsonNode out = fetcher.fetch("alice_lc").orElseThrow();
        assertEquals(120, out.path("solvedTotal").asInt());
        assertEquals(60, out.path("easySolved").asInt());
        assertEquals(50, out.path("mediumSolved").asInt());
        assertEquals(10, out.path("hardSolved").asInt());
        assertEquals(12345, out.path("ranking").asInt());
        assertEquals(75.0, out.path("acceptanceRate").asDouble());
        assertEquals(4, out.path("streak").asInt());
        assertEquals("Two Sum", out.path("recent").get(0).path("title").asText());
        assertEquals(1, out.path("heatmap").size());
        assertEquals(3, out.path("heatmap").get(0).path("count").asInt());
    }

    @Test
    void leetcodeUnknownUserIsEmpty() {
        FakeHttp http = new FakeHttp();
        http.postBody = "{\"data\":{\"matchedUser\":null,\"recentAcSubmissionList\":null}}";
        assertTrue(new LeetCodeStatsFetcher(http, mapper).fetch("ghost").isEmpty());
    }

    @Test
    void gfgWrapperApiParsing() {
        FakeHttp http = new FakeHttp();
        http.bodies.put("geeks-for-geeks-api.vercel.app", """
                {"info":{"codingScore":850,"totalProblemsSolved":210,"instituteRank":12},
                 "solvedStats":{"easy":{"count":100},"medium":{"count":90},"hard":{"count":20}}}
                """);
        JsonNode out = new GfgStatsFetcher(http, mapper).fetch("alicegfg").orElseThrow();
        assertEquals(850, out.path("codingScore").asInt());
        assertEquals(210, out.path("totalProblemsSolved").asInt());
        assertEquals(12, out.path("instituteRank").asInt());
        assertEquals(100, out.path("solvedByDifficulty").path("easy").asInt());
        assertEquals("geeks-for-geeks-api.vercel.app", out.path("source").asText());
    }

    @Test
    void gfgFallsBackToProfilePageAndFailsHonestly() {
        FakeHttp http = new FakeHttp();
        http.bodies.put("geeks-for-geeks-api.vercel.app",
                "{\"info\":{\"codingScore\":0,\"totalProblemsSolved\":0}}");
        http.bodies.put("geeksforgeeks.org/user/",
                "<script>{\"score\":640,\"total_problems_solved\":150,"
                        + "\"institute_rank\":\"7\"}</script>");
        JsonNode out = new GfgStatsFetcher(http, mapper).fetch("alicegfg").orElseThrow();
        assertEquals(640, out.path("codingScore").asInt());
        assertEquals(150, out.path("totalProblemsSolved").asInt());
        assertEquals("geeksforgeeks.org", out.path("source").asText());

        assertTrue(new GfgStatsFetcher(new FakeHttp(), mapper).fetch("ghost").isEmpty(),
                "unverifiable GFG user must be hidden, not zero-filled");
    }
}
