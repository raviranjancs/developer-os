package com.raviranjan.os.integration.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.domain.enums.ProviderType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
 * <p>Heatmap honesty: first choice (Activity Phase 1) is GitHub's
 * official GraphQL API — {@code contributionsCollection
 * .contributionCalendar} (total + weeks/days/count/level/color) —
 * using the server-side {@code GITHUB_TOKEN} (fallback
 * {@code GITHUB_API_TOKEN}), labelled
 * {@code heatmapSource="github-graphql"}. GraphQL requires auth, so
 * when the token is absent/invalid the next choice is the public
 * contributions calendar at github-contributions-api.jogruber.de
 * ({@code ?y=last}), labelled
 * {@code heatmapSource="github-contributions-api.jogruber.de"},
 * {@code heatmapLabel="contributions"}. If that is unreachable, the
 * heatmap falls back to daily counts of the user's public events over
 * the last ~90 days (the window the events API covers), labelled
 * {@code heatmapSource="github-public-events"},
 * {@code heatmapLabel="public activity"} — never presented as
 * contributions. If both fail, {@code heatmap} is empty.
 *
 * <p>The token is server-side only (never sent to browsers/users);
 * it enables GraphQL and raises REST rate limits. Without it the
 * labelled fallbacks above still serve real data.
 *
 * <p>Phase 25 resilience (live failure: Sync Now for a valid user
 * returned a generic error twice): the four calls are independent —
 * only the old code gated everything on the profile call, so one
 * failed request (shared-egress-IP rate limit 403, an invalid
 * platform token 401, a timeout) hid the whole card. Now:
 * <ul>
 *   <li>401/403 with a configured token retries unauthenticated —
 *       public data must not break because an optional token is bad.</li>
 *   <li>Transient failures (5xx / timeout / network) retry once.</li>
 *   <li>Profile missing but repos/events/contributions present still
 *       yields a card (counts that are unknown stay null, never 0).</li>
 *   <li>Total failure returns the specific per-endpoint detail so
 *       the owner sees the real cause, not "try again".</li>
 * </ul>
 */
@Component
public class GitHubStatsFetcher implements StatsFetcher {

    private static final Logger log = LoggerFactory.getLogger(GitHubStatsFetcher.class);

    static final String GRAPHQL_URL = "https://api.github.com/graphql";
    static final String CONTRIBUTIONS_QUERY =
            "query($login:String!){user(login:$login){contributionsCollection{"
            + "contributionCalendar{totalContributions weeks{contributionDays{"
            + "date contributionCount contributionLevel color weekday}}}}}}";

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
        return fetchDetailed(username).payload();
    }

    @Override
    public FetchOutcome fetchDetailed(String username) {
        String clean = normalizeUsername(username);
        String user = StatsFetcher.encodeSegment(clean);

        Call profile = githubCall("profile",
                "https://api.github.com/users/" + user);
        Call repos = githubCall("repositories",
                "https://api.github.com/users/" + user
                        + "/repos?per_page=100&sort=pushed&type=owner");
        Call events = githubCall("public events",
                "https://api.github.com/users/" + user
                        + "/events/public?per_page=100");
        Call contributions = plainCall("contribution calendar",
                "https://github-contributions-api.jogruber.de/v4/" + user + "?y=last");
        // Official GraphQL calendar; skipped (not a failure) w/o token.
        Call graphql = token.isBlank() ? new Call("contribution calendar (GraphQL)", null, null)
                : graphqlCall(clean);
        JsonNode calendar = graphqlCalendar(graphql.node());

        JsonNode profileNode = profile.node();
        boolean profileUsable = profileNode != null && profileNode.isObject()
                && !profileNode.path("login").isMissingNode();
        boolean anyData = profileUsable
                || (repos.node() != null && repos.node().isArray())
                || (events.node() != null && events.node().isArray())
                || (contributions.node() != null
                    && contributions.node().path("contributions").isArray()
                    && !contributions.node().path("contributions").isEmpty())
                || calendar != null;
        List<String> failures = new ArrayList<>();
        boolean heatmapCovered = calendar != null
                || (contributions.node() != null
                    && contributions.node().path("contributions").isArray()
                    && !contributions.node().path("contributions").isEmpty())
                || (events.node() != null && events.node().isArray());
        for (Call call : List.of(profile, repos, events, contributions, graphql)) {
            if (call.detail() == null) continue;
            // A heatmap-source failure covered by the next labelled
            // fallback (GraphQL -> jogruber -> public events) is not
            // partial data; the payload's heatmapSource says which
            // source actually answered.
            if ((call == contributions || call == graphql)
                    && heatmapCovered && anyData) continue;
            failures.add(call.name() + ": " + call.detail());
        }
        if (!anyData) {
            String detail = failures.isEmpty()
                    ? "GitHub returned no usable data for '" + clean + "'."
                    : "GitHub fetch failed (" + String.join("; ", failures) + ").";
            log.warn("[stats] github sync for '{}' failed: {}", clean, detail);
            return FetchOutcome.failed(detail);
        }
        JsonNode effectiveProfile = profileUsable ? profileNode
                : synthesizedProfile(clean, repos.node(), events.node());
        ObjectNode payload = parse(clean, effectiveProfile, repos.node(), events.node(),
                contributions.node(), LocalDate.now(ZoneOffset.UTC), calendar);
        if (!failures.isEmpty()) {
            String detail = "Some GitHub data could not be fetched ("
                    + String.join("; ", failures) + "); showing what was available.";
            log.warn("[stats] github sync for '{}' partial: {}", clean, detail);
            return FetchOutcome.partial(payload, detail);
        }
        return FetchOutcome.ok(payload);
    }

    /** One endpoint attempt: parsed node (null on failure) + detail. */
    private record Call(String name, JsonNode node, String detail) {}

    /**
     * GitHub API call with the resilience rules above. The token is
     * only a rate-limit booster: if GitHub rejects it (401) or
     * forbids the request (403 — bad/SSO-restricted token, or the
     * shared-IP unauthenticated limit), retry once without it before
     * giving up, and retry transient failures once either way.
     */
    private Call githubCall(String name, String url) {
        Map<String, String> headers = new HashMap<>();
        headers.put("Accept", "application/vnd.github+json");
        headers.put("X-GitHub-Api-Version", "2022-11-28");
        boolean useToken = !token.isBlank();
        if (useToken) headers.put("Authorization", "Bearer " + token);

        StatsHttpClient.Result result = http.getDetailed(url, headers);
        if (!result.ok() && useToken
                && (result.status() == 401 || result.status() == 403)) {
            log.warn("[stats] github {} -> {}; retrying without the configured "
                    + "platform token (public data must not depend on it)",
                    name, result.detail());
            Map<String, String> anonymous = new HashMap<>(headers);
            anonymous.remove("Authorization");
            StatsHttpClient.Result retry = http.getDetailed(url, anonymous);
            if (retry.ok()) return parsed(name, retry);
            result = retry;
        } else if (!result.ok() && isTransient(result.status())) {
            StatsHttpClient.Result retry = http.getDetailed(url, headers);
            if (retry.ok()) return parsed(name, retry);
            result = retry;
        }
        return parsed(name, result);
    }

    private Call plainCall(String name, String url) {
        StatsHttpClient.Result result = http.getDetailed(url, Map.of());
        if (!result.ok() && isTransient(result.status())) {
            StatsHttpClient.Result retry = http.getDetailed(url, Map.of());
            if (retry.ok()) result = retry;
        }
        return parsed(name, result);
    }

    /**
     * GitHub GraphQL contributionsCollection. Auth is mandatory, so
     * there is no unauthenticated retry: any failure (invalid token,
     * GraphQL errors array, unknown user) returns a detail and the
     * caller falls back to the labelled jogruber/events heatmap.
     * The token itself is never logged or returned.
     */
    private Call graphqlCall(String username) {
        String name = "contribution calendar (GraphQL)";
        String body;
        try {
            ObjectNode request = objectMapper.createObjectNode();
            request.put("query", CONTRIBUTIONS_QUERY);
            request.putObject("variables").put("login", username);
            body = objectMapper.writeValueAsString(request);
        } catch (Exception e) {
            return new Call(name, null, "could not build GraphQL request");
        }
        Map<String, String> headers = new HashMap<>();
        headers.put("Accept", "application/vnd.github+json");
        headers.put("Authorization", "Bearer " + token);
        StatsHttpClient.Result result = http.postJsonDetailed(GRAPHQL_URL, body, headers);
        if (!result.ok() && isTransient(result.status())) {
            StatsHttpClient.Result retry = http.postJsonDetailed(GRAPHQL_URL, body, headers);
            if (retry.ok()) result = retry;
        }
        Call call = parsed(name, result);
        if (call.node() == null) return call;
        // GraphQL answers HTTP 200 with an errors array for e.g. an
        // unknown login; treat that as failure so fallback engages.
        if (graphqlCalendar(call.node()) == null) {
            String message = call.node().path("errors").path(0).path("message")
                    .asText("no contribution calendar in GraphQL response");
            log.warn("[stats] github GraphQL calendar unavailable: {}", message);
            return new Call(name, null, message);
        }
        return call;
    }

    /** contributionCalendar node, or null when absent/empty. */
    static JsonNode graphqlCalendar(JsonNode root) {
        if (root == null) return null;
        JsonNode calendar = root.path("data").path("user")
                .path("contributionsCollection").path("contributionCalendar");
        return calendar.isObject() && calendar.path("weeks").isArray()
                && !calendar.path("weeks").isEmpty() ? calendar : null;
    }

    private static boolean isTransient(int status) {
        return status == 0 || status == 429 || status >= 500;
    }

    private Call parsed(String name, StatsHttpClient.Result result) {
        if (!result.ok()) return new Call(name, null, result.detail());
        try {
            return new Call(name, objectMapper.readTree(result.body()), null);
        } catch (Exception e) {
            return new Call(name, null, "unreadable response body");
        }
    }

    /**
     * Minimal profile when only repos/events answered: login + URL +
     * avatar from the repo owner / event actor. Counts stay absent
     * (rendered null by {@link #parse}), never invented as 0.
     */
    private JsonNode synthesizedProfile(String username, JsonNode repos, JsonNode events) {
        ObjectNode profile = JsonNodeFactory.instance.objectNode();
        profile.put("login", username);
        profile.put("html_url", "https://github.com/" + username);
        String avatar = null;
        if (repos != null && repos.isArray() && !repos.isEmpty()) {
            avatar = text(repos.get(0).path("owner"), "avatar_url", null);
        }
        if (avatar == null && events != null && events.isArray() && !events.isEmpty()) {
            avatar = text(events.get(0).path("actor"), "avatar_url", null);
        }
        if (avatar != null) profile.put("avatar_url", avatar);
        return profile;
    }

    /** Accept a bare handle, an @handle, or a pasted profile URL. */
    static String normalizeUsername(String username) {
        String id = username == null ? "" : username.trim();
        if (id.contains("://")) {
            id = id.replaceAll("/+$", "");
            int slash = id.lastIndexOf('/');
            if (slash >= 0 && slash + 1 < id.length()) id = id.substring(slash + 1);
        }
        if (id.startsWith("@")) id = id.substring(1);
        return id.trim();
    }

    /** Pure parsing (fixture-testable). Null nodes = that call failed. */
    static ObjectNode parse(String username, JsonNode profile, JsonNode repos,
                            JsonNode events, JsonNode contributions, LocalDate today) {
        return parse(username, profile, repos, events, contributions, today, null);
    }

    static ObjectNode parse(String username, JsonNode profile, JsonNode repos,
                            JsonNode events, JsonNode contributions, LocalDate today,
                            JsonNode graphqlCalendar) {
        JsonNodeFactory f = JsonNodeFactory.instance;
        ObjectNode out = f.objectNode();
        out.put("provider", "github");
        out.put("username", text(profile, "login", username));
        out.put("profileUrl", text(profile, "html_url", "https://github.com/" + username));
        putTextOrNull(out, "name", profile, "name");
        putTextOrNull(out, "avatarUrl", profile, "avatar_url");
        putTextOrNull(out, "bio", profile, "bio");
        // Absent (synthesized profile) stays null — unknown is not 0.
        putIntOrNull(out, "publicRepos", profile, "public_repos");
        putIntOrNull(out, "followers", profile, "followers");
        putIntOrNull(out, "following", profile, "following");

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

        // Heatmap: GraphQL calendar, jogruber calendar, events fallback.
        ArrayNode heatmap = f.arrayNode();
        ArrayNode heatmapWeeks = f.arrayNode();
        String source = null;
        String label = null;
        Long totalContributions = null;
        if (graphqlCalendar != null) {
            long sum = 0;
            for (JsonNode week : graphqlCalendar.path("weeks")) {
                ArrayNode weekDays = f.arrayNode();
                for (JsonNode day : week.path("contributionDays")) {
                    String date = day.path("date").asText("");
                    if (date.isBlank()) continue;
                    ObjectNode d = f.objectNode();
                    d.put("date", date);
                    d.put("count", day.path("contributionCount").asInt(0));
                    d.put("level", contributionLevel(
                            day.path("contributionLevel").asText("")));
                    putTextOrNull(d, "color", day, "color");
                    if (day.path("weekday").isNumber()) {
                        d.put("weekday", day.path("weekday").asInt());
                    } else {
                        d.putNull("weekday");
                    }
                    weekDays.add(d);
                    heatmap.add(d.deepCopy());
                    sum += day.path("contributionCount").asInt(0);
                }
                if (!weekDays.isEmpty()) heatmapWeeks.add(weekDays);
            }
            if (!heatmap.isEmpty()) {
                source = "github-graphql";
                label = "contributions";
                totalContributions = graphqlCalendar.hasNonNull("totalContributions")
                        ? graphqlCalendar.path("totalContributions").asLong() : sum;
            } else {
                heatmapWeeks = f.arrayNode();
            }
        }
        if (heatmap.isEmpty() && contributions != null && contributions.path("contributions").isArray()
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
        // Week columns exactly as GitHub returned them (GraphQL only;
        // empty for fallbacks, whose flat heatmap the UI renders).
        out.set("heatmapWeeks", heatmapWeeks);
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

    /** GraphQL contributionLevel enum -> 0..4 (unknown = 0). */
    static int contributionLevel(String level) {
        return switch (level == null ? "" : level) {
            case "FIRST_QUARTILE" -> 1;
            case "SECOND_QUARTILE" -> 2;
            case "THIRD_QUARTILE" -> 3;
            case "FOURTH_QUARTILE" -> 4;
            default -> 0;
        };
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

    private static void putIntOrNull(ObjectNode out, String key, JsonNode node, String field) {
        JsonNode value = node != null ? node.path(field) : null;
        if (value == null || !value.isNumber()) out.putNull(key);
        else out.put(key, value.asInt());
    }

    private static void putTextOrNull(ObjectNode out, String key, JsonNode node, String field) {
        String value = text(node, field, null);
        if (value == null) out.putNull(key); else out.put(key, value);
    }
}
