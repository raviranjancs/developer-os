package com.raviranjan.os.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.exception.AiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Google Gemini via REST (generateContent), java.net.http only.
 * Platform key from GEMINI_API_KEY (app.integrations.ai.gemini-api-key,
 * shared with the legacy public assistant config), model from
 * GEMINI_MODEL. The key travels in the x-goog-api-key header, never in
 * the URL, and provider error bodies are never logged or returned.
 */
@Service
public class GeminiProvider implements AiProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiProvider.class);
    private static final String BASE_URL =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    private final String platformApiKey;
    private final String model;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public GeminiProvider(
            @Value("${app.integrations.ai.gemini-api-key:}") String platformApiKey,
            @Value("${app.ai.model:gemini-2.5-flash}") String model,
            ObjectMapper objectMapper) {
        this.platformApiKey = platformApiKey != null ? platformApiKey.trim() : "";
        String candidate = model != null ? model.trim() : "";
        // Model goes into the URL path; only allow safe characters.
        this.model = candidate.matches("[A-Za-z0-9._-]{1,100}") ? candidate : "gemini-2.5-flash";
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public String providerKey() { return "gemini"; }

    @Override
    public String model() { return model; }

    @Override
    public boolean platformConfigured() { return !platformApiKey.isBlank(); }

    @Override
    public AiCompletion complete(String apiKeyOverride, String systemPrompt, String userPrompt) {
        return complete(apiKeyOverride, systemPrompt, userPrompt, null, null, null);
    }

    @Override
    public AiCompletion complete(String apiKeyOverride, String systemPrompt, String userPrompt,
                                 String modelOverride, Double temperature, Integer maxTokens) {
        String apiKey = apiKeyOverride != null && !apiKeyOverride.isBlank()
                ? apiKeyOverride.trim() : platformApiKey;
        if (apiKey.isBlank()) {
            throw AiException.notConfigured();
        }
        try {
            ObjectNode body = objectMapper.createObjectNode();
            body.set("systemInstruction", parts(systemPrompt));
            ArrayNode contents = body.putArray("contents");
            ObjectNode turn = contents.addObject();
            turn.put("role", "user");
            turn.set("parts", parts(userPrompt).get("parts"));
            ObjectNode generation = body.putObject("generationConfig");
            generation.put("temperature",
                    temperature != null ? Math.max(0.0, Math.min(2.0, temperature)) : 0.7);
            generation.put("maxOutputTokens",
                    maxTokens != null ? Math.max(64, Math.min(8192, maxTokens)) : 2048);
            generation.put("responseMimeType", "application/json");

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE_URL + effectiveModel(modelOverride) + ":generateContent"))
                    .timeout(Duration.ofSeconds(45))
                    .header("Content-Type", "application/json")
                    .header("x-goog-api-key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(
                            objectMapper.writeValueAsString(body), StandardCharsets.UTF_8))
                    .build();

            HttpResponse<java.io.InputStream> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofInputStream());
            String responseBody;
            try (java.io.InputStream in = response.body()) {
                byte[] bytes = in.readNBytes(1024 * 1024 + 1);
                if (bytes.length > 1024 * 1024) throw AiException.providerError();
                responseBody = new String(bytes, StandardCharsets.UTF_8);
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                // Status only: the body may echo request details.
                log.warn("[ai-studio] Gemini returned HTTP {}", response.statusCode());
                throw AiException.providerError();
            }
            return parse(responseBody);
        } catch (AiException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw AiException.providerError();
        } catch (Exception e) {
            log.warn("[ai-studio] Gemini call failed: {}", e.getClass().getSimpleName());
            throw AiException.providerError();
        }
    }

    /** Per-user model override, only when it is a safe model id. */
    private String effectiveModel(String modelOverride) {
        if (modelOverride != null) {
            String candidate = modelOverride.trim();
            if (candidate.matches("[A-Za-z0-9._-]{1,100}")) return candidate;
        }
        return model;
    }

    private ObjectNode parts(String text) {
        ObjectNode node = objectMapper.createObjectNode();
        node.putArray("parts").addObject().put("text", text != null ? text : "");
        return node;
    }

    private AiCompletion parse(String responseBody) throws Exception {
        JsonNode root = objectMapper.readTree(responseBody);
        StringBuilder text = new StringBuilder();
        JsonNode parts = root.path("candidates").path(0).path("content").path("parts");
        if (parts.isArray()) {
            for (JsonNode part : parts) {
                String chunk = part.path("text").asText("");
                if (!chunk.isEmpty()) text.append(chunk);
            }
        }
        if (text.isEmpty()) {
            throw AiException.providerError();
        }
        int tokens = root.path("usageMetadata").path("totalTokenCount").asInt(0);
        if (tokens <= 0) tokens = Math.max(1, text.length() / 4);
        return new AiCompletion(text.toString(), tokens);
    }
}
