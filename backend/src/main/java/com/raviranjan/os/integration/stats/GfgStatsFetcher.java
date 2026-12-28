package com.raviranjan.os.integration.stats;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.domain.enums.ProviderType;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Per-user GeeksforGeeks public stats (Phase 23). GFG has no official
 * public API, so this tries the same two public sources the legacy
 * platform provider used, in order, and labels which one answered:
 * <ol>
 *   <li>the community wrapper geeks-for-geeks-api.vercel.app/{user}
 *       ({@code source="geeks-for-geeks-api.vercel.app"});</li>
 *   <li>the public profile page's embedded JSON
 *       ({@code source="geeksforgeeks.org"}).</li>
 * </ol>
 * If neither yields real numbers the result is empty (provider hidden
 * / stale cache served) — zeros are never invented for a user we
 * could not verify.
 */
@Component
public class GfgStatsFetcher implements StatsFetcher {

    private final StatsHttpClient http;
    private final ObjectMapper objectMapper;

    public GfgStatsFetcher(StatsHttpClient http, ObjectMapper objectMapper) {
        this.http = http;
        this.objectMapper = objectMapper;
    }

    @Override
    public ProviderType provider() {
        return ProviderType.GFG;
    }

    @Override
    public Optional<JsonNode> fetch(String username) {
        String user = StatsFetcher.encodeSegment(username);
        Optional<JsonNode> viaApi = http
                .get("https://geeks-for-geeks-api.vercel.app/" + user, Map.of())
                .flatMap(body -> {
                    try {
                        return parseApi(username.trim(), objectMapper.readTree(body));
                    } catch (Exception e) {
                        return Optional.empty();
                    }
                });
        if (viaApi.isPresent()) return viaApi;
        return http.get("https://www.geeksforgeeks.org/user/" + user + "/", Map.of())
                .flatMap(html -> parseProfileHtml(username.trim(), html));
    }

    /** Pure parsing of the wrapper API shape (fixture-testable). */
    static Optional<JsonNode> parseApi(String username, JsonNode root) {
        JsonNode info = root != null ? root.path("info") : null;
        if (info == null || info.isMissingNode() || !info.isObject()) {
            return Optional.empty();
        }
        int score = info.path("codingScore").asInt(0);
        int solved = info.path("totalProblemsSolved").asInt(0);
        // The wrapper answers zeroed info for unknown users; only a
        // positive score/solved count verifies the profile exists.
        if (score <= 0 && solved <= 0) return Optional.empty();

        ObjectNode out = base(username, "geeks-for-geeks-api.vercel.app");
        out.put("codingScore", score);
        out.put("totalProblemsSolved", solved);
        int rank = info.path("instituteRank").asInt(0);
        if (rank > 0) out.put("instituteRank", rank); else out.putNull("instituteRank");
        putOptionalInt(out, "currentStreak", info, "currentStreak");
        putOptionalInt(out, "maxStreak", info, "maxStreak");

        // solvedStats shape varies ({easy:{count:n}} or {easy:n}); read defensively.
        JsonNode solvedStats = root.path("solvedStats");
        if (solvedStats.isObject()) {
            ObjectNode byDifficulty = JsonNodeFactory.instance.objectNode();
            for (String level : new String[]{"basic", "easy", "medium", "hard"}) {
                JsonNode node = solvedStats.path(level);
                if (node.isObject() && node.hasNonNull("count")) {
                    byDifficulty.put(level, node.path("count").asInt(0));
                } else if (node.isNumber()) {
                    byDifficulty.put(level, node.asInt(0));
                }
            }
            if (!byDifficulty.isEmpty()) out.set("solvedByDifficulty", byDifficulty);
        }
        return Optional.of(out);
    }

    /** Pure parsing of the public profile page's embedded JSON. */
    static Optional<JsonNode> parseProfileHtml(String username, String html) {
        if (html == null || html.isBlank()) return Optional.empty();
        Integer score = firstInt(html, "\"score\"\\s*:\\s*(\\d+)");
        Integer solved = firstInt(html, "\"total_problems_solved\"\\s*:\\s*(\\d+)");
        if (score == null && solved == null) return Optional.empty();
        ObjectNode out = base(username, "geeksforgeeks.org");
        if (score != null) out.put("codingScore", score); else out.putNull("codingScore");
        if (solved != null) out.put("totalProblemsSolved", solved);
        else out.putNull("totalProblemsSolved");
        Integer rank = firstInt(html, "\"institute_rank\"\\s*:\\s*\"?(\\d+)\"?");
        if (rank != null && rank > 0) out.put("instituteRank", rank);
        else out.putNull("instituteRank");
        return Optional.of(out);
    }

    private static ObjectNode base(String username, String source) {
        ObjectNode out = JsonNodeFactory.instance.objectNode();
        out.put("provider", "gfg");
        out.put("username", username);
        out.put("profileUrl", "https://www.geeksforgeeks.org/user/" + username);
        out.put("source", source);
        return out;
    }

    private static void putOptionalInt(ObjectNode out, String key, JsonNode node, String field) {
        if (node.hasNonNull(field) && node.path(field).isNumber()) {
            out.put(key, node.path(field).asInt(0));
        }
    }

    private static Integer firstInt(String text, String regex) {
        Matcher matcher = Pattern.compile(regex).matcher(text);
        if (!matcher.find()) return null;
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
