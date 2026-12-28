package com.raviranjan.os.integration.stats;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;

/**
 * JDK HttpClient implementation: short timeouts (a slow platform must
 * not stall a public page), a descriptive User-Agent, response-size
 * cap, and empty-on-any-failure semantics.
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
        return send(HttpRequest.newBuilder().GET(), url, headers, null);
    }

    @Override
    public Optional<String> postJson(String url, String jsonBody,
                                     Map<String, String> headers) {
        return send(HttpRequest.newBuilder()
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody)),
                url, headers, "application/json");
    }

    private Optional<String> send(HttpRequest.Builder builder, String url,
                                  Map<String, String> headers, String contentType) {
        try {
            URI uri = URI.create(url);
            builder.uri(uri)
                    .timeout(Duration.ofSeconds(8))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json");
            if (contentType != null) builder.header("Content-Type", contentType);
            if (headers != null) headers.forEach(builder::header);
            HttpResponse<String> response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.debug("[stats] {} {} -> HTTP {}",
                        uri.getHost(), uri.getPath(), response.statusCode());
                return Optional.empty();
            }
            String body = response.body();
            if (body == null || body.isBlank() || body.length() > MAX_BODY_CHARS) {
                return Optional.empty();
            }
            return Optional.of(body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (Exception e) {
            log.debug("[stats] fetch failed: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
