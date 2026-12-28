package com.raviranjan.os.integration.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.domain.enums.ProviderType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Per-user GitHub public stats (Phase 23): profile, public repos +
 * star total, recent public-events feed, and a contribution heatmap.
 *
 * <p>Heatmap honesty: first choice is the public contributions
 * calendar at github-contributions-api.jogruber.de ({@code ?y=last}),
 * labelled {@code heatmapSource="github-contributions-api.jogruber.de"},
 * {@code heatmapLabel="contributions"}. If that is unreachable, the
 * heatmap falls back to daily counts of the user's public events over
 * the last ~90 days (the window the events API covers), labelled
 * {@code heatmapSource="github-public-events"},
 * {@code heatmapLabel="public activity"} — never presented as
 * contributions. If both fail, {@code heatmap} is empty.
 *
 * <p>No token is required (public API); an optional GITHUB_TOKEN /
 * GITHUB_API_TOKEN env var only raises the rate limit.
 */
@Component
public class GitHubStatsFetcher implements StatsFetcher {

    private final StatsHttpClient http;
    private final ObjectMapper objectMapper;
    private final String token;

    public GitHubStatsFetcher(StatsHttpClient http, ObjectMapper objectMapper,
                              @Value("${GITHUB_TOKEN:${GITHUB_API_TOKEN:}}") String token) {
        this.http = http;
        this.objectMapper = objectMapper;
        this.token = token != null ? token.trim() : "";
    }

    @Override
    public ProviderType provider() {
        return ProviderType.GITHUB;
    }

    @Override
    public Optional<JsonNode> fetch(String username) {
        String user = StatsFetcher.encodeSegment(username);
        Map<String, String> headers = new HashMap<>();
        headers.put("Accept", "application/vnd.github+json");
        headers.put("X-GitHub-Api-Version", "2022-11-28");
        if (!token.isBlank()) headers.put("Authorization", "Bearer " + token);

        JsonNode profile = getJson("https://api.github.com/users/" + user, headers)
                .orElse(null);
        if (profile == null || !profile.isObject() || profile.path("login").isMissingNode()) {
            return Optional.empty();
        }
        JsonNode repos = getJson("https://api.github.com/users/" + user
                + "/repos?per_page=100&sort=pushed&type=owner", headers).orElse(null);
        JsonNode events = getJson("https://api.github.com/users/" + user
                + "/events/public?per_page=100", headers).orElse(null);
        JsonNode contributions = getJson(
                "https://github-contributions-api.jogruber.de/v4/" + user + "?y=last",
                Map.of()).orElse(null);
        return Optional.of(parse(username.trim(), profile, repos, events,
                contributions, LocalDate.now(ZoneOffset.UTC)));
    }

    private Optional<JsonNode> getJson(String url, Map<String, String> headers) {
        return http.get(url, headers).flatMap(body -> {
            try {
                return Optional.of(objectMapper.readTree(body));
            } catch (Exception e) {
                return Optional.empty();
            }
        });
    }

    /** Pure parsing (fixture-testable). Null nodes = that call failed. */
    static ObjectNode parse(String username, JsonNode profile, JsonNode repos,
                            JsonNode events, JsonNode contributions, LocalDate today) {
        JsonNodeFactory f = JsonNodeFactory.instance;
        ObjectNode out = f.objectNode();
        out.put("provider", "github");
        out.put("username", text(profile, "login", username));
        out.put("profileUrl", text(profile, "html_url", "https://github.com/" + username));
        putTextOrNull(out, "name", profile, "name");
        putTextOrNull(out, "avatarUrl", profile, "avatar_url");
        putTextOrNull(out, "bio", profile, "bio");
        out.put("publicRepos", profile.path("public_repos").asInt(0));
        out.put("followers", profile.path("followers").asInt(0));
        out.put("following", profile.path("following").asInt(0));

        // Repos + stars (sum over the returned page; basis labelled).
        ArrayNode repoList = f.arrayNode();
        if (repos != null && repos.isArray()) {
            long stars = 0;
            List<JsonNode> sorted = new ArrayList<>();
            repos.forEach(sorted::add);
            for (JsonNode repo : sorted) stars += repo.path("stargazers_count").asLong(0);
            out.put("totalStars", stars);
            out.put("starsBasis", repos.size() >= 100
                    ? "sum of 100 most recently pushed public repos"
                    : "sum of public repos");
            sorted.sort(Comparator.comparingLong(
                    (JsonNode r) -> r.path("stargazers_count").asLong(0)).reversed());
            for (JsonNode repo : sorted.subList(0, Math.min(6, sorted.size()))) {
                ObjectNode r = f.objectNode();
                r.put("name", text(repo, "name", null));
                r.put("fullName", text(repo, "full_name", null));
                putTextOrNull(r, "description", repo, "description");
                putTextOrNull(r, "language", repo, "language");
                r.put("stars", repo.path("stargazers_count").asLong(0));
                r.put("forks", repo.path("forks_count").asLong(0));
                r.put("url", text(repo, "html_url", null));
                putTextOrNull(r, "pushedAt", repo, "pushed_at");
                repoList.add(r);
            }
        } else {
            out.putNull("totalStars");
            out.putNull("starsBasis");
        }
        out.set("repositories", repoList);

        // Recent public activity feed.
        ArrayNode recent = f.arrayNode();
        if (events != null && events.isArray()) {
            for (JsonNode event : events) {
                if (recent.size() >= 10) break;
                ObjectNode item = parseEvent(event);
                if (item != null) recent.add(item);
            }
        }
        out.set("recent", recent);

        // Heatmap: contributions calendar first, events fallback.
        ArrayNode heatmap = f.arrayNode();
        String source = null;
        String label = null;
        Long totalContributions = null;
        if (contributions != null && contributions.path("contributions").isArray()
                && !contributions.path("contributions").isEmpty()) {
            long sum = 0;
            for (JsonNode day : contributions.path("contributions")) {
                String date = day.path("date").asText("");
                if (date.isBlank()) continue;
                ObjectNode d = f.objectNode();
                d.put("date", date);
                d.put("count", day.path("count").asInt(0));
                d.put("level", day.path("level").asInt(0));
                heatmap.add(d);
                sum += day.path("count").asInt(0);
            }
            if (!heatmap.isEmpty()) {
                source = "github-contributions-api.jogruber.de";
                label = "contributions";
                JsonNode total = contributions.path("total");
                totalContributions = total.hasNonNull("lastYear")
                        ? total.path("lastYear").asLong() : sum;
            }
        }
        if (heatmap.isEmpty() && events != null && events.isArray()) {
            heatmap = eventsHeatmap(events, today);
            source = "github-public-events";
            label = "public activity";
        }
        out.set("heatmap", heatmap);
        if (source == null) {
            out.putNull("heatmapSource");
            out.putNull("heatmapLabel");
        } else {
            out.put("heatmapSource", source);
            out.put("heatmapLabel", label);
        }
        if (totalContributions == null) out.putNull("totalContributions");
        else out.put("totalContributions", totalContributions);
        return out;
    }

    /** Daily public-event counts for the last 90 days (UTC), zero-filled. */
    static ArrayNode eventsHeatmap(JsonNode events, LocalDate today) {
        JsonNodeFactory f = JsonNodeFactory.instance;
        Map<LocalDate, Integer> counts = new HashMap<>();
        LocalDate start = today.minusDays(89);
        for (JsonNode event : events) {
            String created = event.path("created_at").asText("");
            if (created.length() < 10) continue;
            try {
                LocalDate day = LocalDate.parse(created.substring(0, 10));
                if (!day.isBefore(start) && !day.isAfter(today)) {
                    counts.merge(day, 1, Integer::sum);
                }
            } catch (Exception ignored) {
                // Not a date: skip, never guess.
            }
        }
        ArrayNode heatmap = f.arrayNode();
        for (LocalDate day = start; !day.isAfter(today); day = day.plusDays(1)) {
            int count = counts.getOrDefault(day, 0);
            ObjectNode d = f.objectNode();
            d.put("date", day.toString());
            d.put("count", count);
            d.put("level", count == 0 ? 0 : count == 1 ? 1 : count <= 3 ? 2
                    : count <= 6 ? 3 : 4);
            heatmap.add(d);
        }
        return heatmap;
    }

    private static ObjectNode parseEvent(JsonNode event) {
        String type = event.path("type").asText("");
        if (type.isBlank()) return null;
        JsonNodeFactory f = JsonNodeFactory.instance;
        String repo = event.path("repo").path("name").asText("");
        JsonNode payload = event.path("payload");
        String title;
        String url = repo.isBlank() ? null : "https://github.com/" + repo;
        switch (type) {
            case "PushEvent" -> {
                int commits = payload.path("size").asInt(
                        payload.path("commits").isArray() ? payload.path("commits").size() : 0);
                title = "Pushed " + Math.max(commits, 1) + (commits == 1 ? " commit" : " commits")
                        + (repo.isBlank() ? "" : " to " + repo);
            }
            case "PullRequestEvent" -> {
                title = capitalize(payload.path("action").asText("opened"))
                        + " pull request" + (repo.isBlank() ? "" : " in " + repo);
                url = text(payload.path("pull_request"), "html_url", url);
            }
            case "IssuesEvent" -> {
                title = capitalize(payload.path("action").asText("opened"))
                        + " issue" + (repo.isBlank() ? "" : " in " + repo);
                url = text(payload.path("issue"), "html_url", url);
            }
            case "IssueCommentEvent" -> {
                title = "Commented on an issue" + (repo.isBlank() ? "" : " in " + repo);
                url = text(payload.path("comment"), "html_url", url);
            }
            case "CreateEvent" -> title = "Created "
                    + payload.path("ref_type").asText("repository")
                    + (repo.isBlank() ? "" : " " + repo);
            case "WatchEvent" -> title = "Starred " + repo;
            case "ForkEvent" -> title = "Forked " + repo;
            case "ReleaseEvent" -> {
                title = "Published release "
                        + payload.path("release").path("tag_name").asText("")
                        + (repo.isBlank() ? "" : " of " + repo);
                url = text(payload.path("release"), "html_url", url);
            }
            case "PublicEvent" -> title = "Made " + repo + " public";
            default -> title = type.replace("Event", "")
                    + (repo.isBlank() ? "" : " in " + repo);
        }
        ObjectNode item = f.objectNode();
        item.put("type", type);
        item.put("title", title.trim());
        if (repo.isBlank()) item.putNull("repo"); else item.put("repo", repo);
        if (url == null) item.putNull("url"); else item.put("url", url);
        putTextOrNull(item, "createdAt", event, "created_at");
        return item;
    }

    private static String capitalize(String s) {
        return s == null || s.isBlank() ? s
                : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String text(JsonNode node, String field, String fallback) {
        JsonNode value = node != null ? node.path(field) : null;
        return value != null && value.isTextual() && !value.asText().isBlank()
                ? value.asText() : fallback;
    }

    private static void putTextOrNull(ObjectNode out, String key, JsonNode node, String field) {
        String value = text(node, field, null);
        if (value == null) out.putNull(key); else out.put(key, value);
    }
}
