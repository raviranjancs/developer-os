package com.raviranjan.os.integration.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.domain.enums.ProviderType;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Per-user LeetCode public stats (Phase 23) via the public GraphQL
 * endpoint the leetcode.com profile page itself uses: solved counts
 * by difficulty, ranking, streak/active days, submission-calendar
 * heatmap and recent accepted submissions. No auth; unknown user
 * (matchedUser null) or any failure returns empty.
 */
@Component
public class LeetCodeStatsFetcher implements StatsFetcher {

    private static final String QUERY =
            "query getUserProfile($username: String!) { "
            + "matchedUser(username: $username) { "
            + "username "
            + "submitStats: submitStatsGlobal { "
            + "acSubmissionNum { difficulty count submissions } "
            + "totalSubmissionNum { difficulty count submissions } } "
            + "profile { ranking reputation } "
            + "userCalendar { streak totalActiveDays submissionCalendar } } "
            + "recentAcSubmissionList(username: $username, limit: 10) "
            + "{ id title titleSlug timestamp } }";

    private final StatsHttpClient http;
    private final ObjectMapper objectMapper;

    public LeetCodeStatsFetcher(StatsHttpClient http, ObjectMapper objectMapper) {
        this.http = http;
        this.objectMapper = objectMapper;
    }

    @Override
    public ProviderType provider() {
        return ProviderType.LEETCODE;
    }

    @Override
    public Optional<JsonNode> fetch(String username) {
        String body;
        try {
            ObjectNode request = objectMapper.createObjectNode();
            request.put("query", QUERY);
            request.putObject("variables").put("username", username.trim());
            body = objectMapper.writeValueAsString(request);
        } catch (Exception e) {
            return Optional.empty();
        }
        return http.postJson("https://leetcode.com/graphql", body,
                        Map.of("Referer", "https://leetcode.com/"))
                .flatMap(response -> {
                    try {
                        return parse(username.trim(), objectMapper.readTree(response));
                    } catch (Exception e) {
                        return Optional.empty();
                    }
                });
    }

    /** Pure parsing (fixture-testable). Empty when the user is unknown. */
    static Optional<JsonNode> parse(String username, JsonNode root) {
        JsonNode data = root != null ? root.path("data") : null;
        JsonNode user = data != null ? data.path("matchedUser") : null;
        if (user == null || user.isMissingNode() || user.isNull()) {
            return Optional.empty();
        }
        JsonNodeFactory f = JsonNodeFactory.instance;
        ObjectNode out = f.objectNode();
        out.put("provider", "leetcode");
        String resolved = user.path("username").asText(username);
        out.put("username", resolved);
        out.put("profileUrl", "https://leetcode.com/u/" + resolved);

        Map<String, Integer> solved = new TreeMap<>();
        long acceptedSubmissions = 0;
        long totalSubmissions = 0;
        JsonNode stats = user.path("submitStats");
        for (JsonNode row : stats.path("acSubmissionNum")) {
            solved.put(row.path("difficulty").asText(""), row.path("count").asInt(0));
            if ("All".equalsIgnoreCase(row.path("difficulty").asText(""))) {
                acceptedSubmissions = row.path("submissions").asLong(0);
            }
        }
        for (JsonNode row : stats.path("totalSubmissionNum")) {
            if ("All".equalsIgnoreCase(row.path("difficulty").asText(""))) {
                totalSubmissions = row.path("submissions").asLong(0);
            }
        }
        out.put("solvedTotal", solved.getOrDefault("All", 0));
        out.put("easySolved", solved.getOrDefault("Easy", 0));
        out.put("mediumSolved", solved.getOrDefault("Medium", 0));
        out.put("hardSolved", solved.getOrDefault("Hard", 0));
        if (totalSubmissions > 0) {
            out.put("acceptanceRate",
                    Math.round(acceptedSubmissions * 1000.0 / totalSubmissions) / 10.0);
        } else {
            out.putNull("acceptanceRate");
        }

        int ranking = user.path("profile").path("ranking").asInt(0);
        if (ranking > 0) out.put("ranking", ranking); else out.putNull("ranking");
        out.put("reputation", user.path("profile").path("reputation").asInt(0));

        JsonNode calendar = user.path("userCalendar");
        out.put("streak", calendar.path("streak").asInt(0));
        out.put("totalActiveDays", calendar.path("totalActiveDays").asInt(0));
        out.set("heatmap", parseSubmissionCalendar(
                calendar.path("submissionCalendar").asText(null)));
        out.put("heatmapLabel", "submissions");
        out.put("heatmapSource", "leetcode.com/graphql");

        ArrayNode recent = f.arrayNode();
        for (JsonNode sub : data.path("recentAcSubmissionList")) {
            String title = sub.path("title").asText("");
            String slug = sub.path("titleSlug").asText("");
            if (title.isBlank() || slug.isBlank()) continue;
            ObjectNode item = f.objectNode();
            item.put("title", title);
            item.put("titleSlug", slug);
            item.put("url", "https://leetcode.com/problems/" + slug + "/");
            long ts = sub.path("timestamp").asLong(0L);
            if (ts > 0) item.put("occurredAt", Instant.ofEpochSecond(ts).toString());
            else item.putNull("occurredAt");
            recent.add(item);
            if (recent.size() >= 10) break;
        }
        out.set("recent", recent);
        return Optional.of(out);
    }

    /** submissionCalendar is a JSON string: {"<epochSeconds>": count, ...}. */
    static ArrayNode parseSubmissionCalendar(String json) {
        JsonNodeFactory f = JsonNodeFactory.instance;
        ArrayNode heatmap = f.arrayNode();
        if (json == null || json.isBlank()) return heatmap;
        try {
            JsonNode calendar = new ObjectMapper().readTree(json);
            Map<LocalDate, Integer> byDay = new TreeMap<>();
            calendar.fields().forEachRemaining(entry -> {
                try {
                    LocalDate day = Instant.ofEpochSecond(Long.parseLong(entry.getKey()))
                            .atZone(ZoneOffset.UTC).toLocalDate();
                    byDay.merge(day, entry.getValue().asInt(0), Integer::sum);
                } catch (Exception ignored) {
                    // Skip unparseable entries.
                }
            });
            byDay.forEach((day, count) -> {
                ObjectNode d = f.objectNode();
                d.put("date", day.toString());
                d.put("count", count);
                d.put("level", count == 0 ? 0 : count == 1 ? 1 : count <= 3 ? 2
                        : count <= 6 ? 3 : 4);
                heatmap.add(d);
            });
        } catch (Exception ignored) {
            // Malformed calendar: empty heatmap, stats still served.
        }
        return heatmap;
    }
}
