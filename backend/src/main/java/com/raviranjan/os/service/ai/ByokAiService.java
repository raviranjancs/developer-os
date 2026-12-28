package com.raviranjan.os.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.raviranjan.os.domain.entity.AiConfiguration;
import com.raviranjan.os.domain.entity.UserAiKey;
import com.raviranjan.os.exception.AiException;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.RateLimitExceededException;
import com.raviranjan.os.repository.AiConfigurationRepository;
import com.raviranjan.os.repository.UserAiKeyRepository;
import com.raviranjan.os.security.CredentialEncryptionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Phase 20 BYOK gateway: every user brings their own provider + model +
 * API key (GEMINI / OPENAI / ANTHROPIC / OPENROUTER / CUSTOM
 * OpenAI-compatible). Provider/model/baseUrl selection lives on the
 * owner's AiConfiguration row; the key lives AES-GCM encrypted in
 * user_ai_keys and is never returned or logged (masked hint only).
 *
 * Resolution for a completion: owner's BYOK key + selected provider
 * first; otherwise the platform GEMINI_API_KEY (Gemini + platform
 * model); otherwise honestly not configured.
 *
 * Provider wire formats: Gemini generateContent, OpenAI/OpenRouter/
 * Custom chat/completions, Anthropic messages. All calls go through
 * {@link AiHttpClient} (mockable, no redirects, 1MB response cap,
 * timeouts). CUSTOM base URLs pass {@link SsrfGuard} on save and again
 * before every call.
 */
@Service
public class ByokAiService {

    private static final Logger log = LoggerFactory.getLogger(ByokAiService.class);
    static final int TEST_RATE_LIMIT_PER_MINUTE = 5;

    private final UserAiKeyRepository userAiKeyRepository;
    private final AiConfigurationRepository configRepository;
    private final CredentialEncryptionService encryptionService;
    private final AiHttpClient httpClient;
    private final SsrfGuard ssrfGuard;
    private final ObjectMapper objectMapper;
    private final String platformApiKey;
    private final String platformModel;

    private final Map<UUID, Deque<Instant>> testBuckets = new ConcurrentHashMap<>();

    @Autowired
    public ByokAiService(UserAiKeyRepository userAiKeyRepository,
                         AiConfigurationRepository configRepository,
                         CredentialEncryptionService encryptionService,
                         AiHttpClient httpClient,
                         SsrfGuard ssrfGuard,
                         ObjectMapper objectMapper,
                         @Value("${app.integrations.ai.gemini-api-key:}") String platformApiKey,
                         @Value("${app.ai.model:gemini-2.5-flash}") String platformModel) {
        this.userAiKeyRepository = userAiKeyRepository;
        this.configRepository = configRepository;
        this.encryptionService = encryptionService;
        this.httpClient = httpClient;
        this.ssrfGuard = ssrfGuard;
        this.objectMapper = objectMapper;
        this.platformApiKey = platformApiKey != null ? platformApiKey.trim() : "";
        String candidate = platformModel != null ? platformModel.trim() : "";
        this.platformModel = candidate.matches("[A-Za-z0-9._-]{1,100}")
                ? candidate : "gemini-2.5-flash";
    }

    /** Effective settings for one completion. apiKey is never serialized. */
    public record Resolved(AiProviderType provider, String model, String baseUrl,
                           String apiKey, boolean byok) {}

    public record TestResult(boolean ok, String message, String provider,
                             String model, long latencyMs) {}

    public boolean platformConfigured() {
        return !platformApiKey.isBlank();
    }

    public String platformModel() {
        return platformModel;
    }

    // ------------------------------------------------------------- resolve

    /**
     * Owner's effective AI settings: BYOK (selected provider/model) when a
     * decryptable key is stored, else platform Gemini, else empty.
     */
    public Optional<Resolved> resolve(UUID ownerId) {
        Optional<UserAiKey> keyRow = userAiKeyRepository.findByUserId(ownerId);
        if (keyRow.isPresent()) {
            String key = decryptOrNull(keyRow.get());
            if (key != null) {
                AiConfiguration config = configRepository.findByOwnerId(ownerId).orElse(null);
                AiProviderType provider = AiProviderType.parse(
                        config != null && config.getProvider() != null
                                ? config.getProvider() : keyRow.get().getProvider());
                String model = effectiveModel(provider,
                        config != null ? config.getModelName() : null);
                String baseUrl = config != null ? config.getBaseUrl() : null;
                return Optional.of(new Resolved(provider, model, baseUrl, key, true));
            }
        }
        if (platformConfigured()) {
            return Optional.of(new Resolved(AiProviderType.GEMINI, platformModel,
                    null, platformApiKey, false));
        }
        return Optional.empty();
    }

    private String effectiveModel(AiProviderType provider, String stored) {
        if (stored != null && !stored.isBlank()
                && !AiProviderType.modelLooksForeign(provider, stored)) {
            try {
                return AiProviderType.validateModel(provider, stored);
            } catch (BadRequestException ignored) {
                // fall through to the provider default
            }
        }
        return provider.defaultModel();
    }

    private String decryptOrNull(UserAiKey row) {
        try {
            String key = encryptionService.decrypt(row.getEncryptedKey());
            return key != null && !key.isBlank() ? key.trim() : null;
        } catch (Exception e) {
            log.warn("[byok] stored key could not be decrypted");
            return null;
        }
    }

    // ------------------------------------------------------------- save key

    /**
     * Save/replace the owner's key and/or provider selection. apiKey may
     * be null/blank only when a key is already stored (settings-only
     * update). Validation (provider/model/baseUrl SSRF) happens before
     * anything is persisted. Returns the masked hint.
     */
    @Transactional
    public String saveKeyAndSelection(UUID ownerId, String providerRaw, String modelRaw,
                                      String baseUrlRaw, String apiKeyRaw) {
        AiConfiguration config = configRepository.findByOwnerId(ownerId)
                .orElseGet(() -> defaultConfig(ownerId));
        AiProviderType provider = providerRaw != null && !providerRaw.isBlank()
                ? AiProviderType.parse(providerRaw)
                : AiProviderType.parse(config.getProvider());
        boolean providerChanged = provider != AiProviderType.parse(config.getProvider());
        String model;
        if (modelRaw != null && !modelRaw.isBlank()) {
            model = AiProviderType.validateModel(provider, modelRaw);
        } else if (providerChanged || AiProviderType.modelLooksForeign(
                provider, config.getModelName())) {
            model = AiProviderType.validateModel(provider, null);
        } else {
            model = AiProviderType.validateModel(provider, config.getModelName());
        }
        String baseUrl = null;
        if (provider == AiProviderType.CUSTOM) {
            String candidate = baseUrlRaw != null && !baseUrlRaw.isBlank()
                    ? baseUrlRaw : config.getBaseUrl();
            baseUrl = ssrfGuard.validateBaseUrl(candidate);
        } else if (baseUrlRaw != null && !baseUrlRaw.isBlank()) {
            // Stored for a later switch to CUSTOM, still SSRF-checked now.
            baseUrl = ssrfGuard.validateBaseUrl(baseUrlRaw);
        } else {
            baseUrl = config.getBaseUrl();
        }

        Optional<UserAiKey> existing = userAiKeyRepository.findByUserId(ownerId);
        String apiKey = apiKeyRaw != null ? apiKeyRaw.trim() : "";
        if (!apiKey.isEmpty()) {
            validateApiKey(apiKey);
        } else if (existing.isEmpty()) {
            throw new BadRequestException("A valid API key is required");
        }

        config.setProvider(provider.name());
        config.setModelName(model);
        config.setBaseUrl(baseUrl);
        configRepository.save(config);

        UserAiKey row = existing.orElseGet(UserAiKey::new);
        row.setUserId(ownerId);
        row.setProvider(provider.name());
        if (!apiKey.isEmpty()) {
            row.setEncryptedKey(encryptionService.encrypt(apiKey));
            row.setMaskedHint(mask(apiKey));
        }
        userAiKeyRepository.save(row);
        return row.getMaskedHint();
    }

    /** Update only the provider/model/baseUrl selection (no key change). */
    @Transactional
    public void saveSelection(UUID ownerId, AiConfiguration config,
                              String providerRaw, String modelRaw, String baseUrlRaw) {
        AiProviderType provider = providerRaw != null && !providerRaw.isBlank()
                ? AiProviderType.parse(providerRaw)
                : AiProviderType.parse(config.getProvider());
        boolean providerChanged = provider != AiProviderType.parse(config.getProvider());
        String model;
        if (modelRaw != null && !modelRaw.isBlank()) {
            model = AiProviderType.validateModel(provider, modelRaw);
        } else if (providerChanged) {
            model = AiProviderType.validateModel(provider, null);
        } else {
            model = config.getModelName();
        }
        String baseUrl = config.getBaseUrl();
        if (baseUrlRaw != null) {
            baseUrl = baseUrlRaw.isBlank() ? null : ssrfGuard.validateBaseUrl(baseUrlRaw);
        }
        if (provider == AiProviderType.CUSTOM
                && (baseUrl == null || baseUrl.isBlank())) {
            throw new BadRequestException(
                    "baseUrl is required for a CUSTOM provider (https OpenAI-compatible endpoint)");
        }
        if (baseUrl != null && !baseUrl.isBlank()) {
            baseUrl = ssrfGuard.validateBaseUrl(baseUrl);
        }
        config.setProvider(provider.name());
        if (model != null) config.setModelName(model);
        config.setBaseUrl(baseUrl);
    }

    @Transactional
    public void deleteKey(UUID ownerId) {
        userAiKeyRepository.findByUserId(ownerId)
                .ifPresent(row -> userAiKeyRepository.deleteByUserId(ownerId));
    }

    public Optional<UserAiKey> keyRow(UUID ownerId) {
        return userAiKeyRepository.findByUserId(ownerId);
    }

    public static void validateApiKey(String key) {
        if (key.length() < 10 || key.length() > 500
                || key.chars().anyMatch(c -> c <= ' ' || c == 0x7f)) {
            throw new BadRequestException("A valid API key is required");
        }
    }

    public static String mask(String key) {
        return "••••" + key.substring(key.length() - 4);
    }

    private AiConfiguration defaultConfig(UUID ownerId) {
        AiConfiguration config = new AiConfiguration();
        config.setOwnerId(ownerId);
        config.setEnabled(true);
        config.setSystemPrompt("You are the AI assistant on this person's portfolio page.");
        config.setModelName(platformModel);
        config.setTemperature(0.3);
        config.setMaxTokens(1024);
        config.setProvider(AiProviderType.GEMINI.name());
        return config;
    }

    // ------------------------------------------------------------- complete

    public AiProvider.AiCompletion complete(Resolved resolved, String systemPrompt,
                                            String userPrompt, Double temperature,
                                            Integer maxTokens) {
        ProviderCall call = buildCall(resolved, systemPrompt, userPrompt,
                temperature, maxTokens);
        AiHttpClient.AiHttpResponse response = send(call);
        if (response.status() < 200 || response.status() >= 300) {
            log.warn("[byok] {} returned HTTP {}", resolved.provider(), response.status());
            throw providerErrorForStatus(response.status());
        }
        return parse(resolved.provider(), response.body());
    }

    /**
     * Test unsaved (or stored) settings with a tiny completion. Provider
     * failures return ok=false with an honest category message; invalid
     * input (incl. SSRF-blocked baseUrl) is a 400. Rate limited per owner
     * so the endpoint cannot be used as an SSRF/key-guessing oracle.
     */
    public TestResult testConnection(UUID ownerId, String providerRaw, String modelRaw,
                                     String baseUrlRaw, String apiKeyRaw) {
        checkTestRateLimit(ownerId);
        AiConfiguration config = configRepository.findByOwnerId(ownerId).orElse(null);
        AiProviderType provider = providerRaw != null && !providerRaw.isBlank()
                ? AiProviderType.parse(providerRaw)
                : AiProviderType.parse(config != null ? config.getProvider() : null);
        String model = modelRaw != null && !modelRaw.isBlank()
                ? AiProviderType.validateModel(provider, modelRaw)
                : effectiveModel(provider, config != null ? config.getModelName() : null);
        if (model == null) {
            throw new BadRequestException("model is required for a CUSTOM provider");
        }
        String baseUrl = null;
        if (provider == AiProviderType.CUSTOM) {
            String candidate = baseUrlRaw != null && !baseUrlRaw.isBlank()
                    ? baseUrlRaw : (config != null ? config.getBaseUrl() : null);
            baseUrl = ssrfGuard.validateBaseUrl(candidate);
        }
        String apiKey = apiKeyRaw != null ? apiKeyRaw.trim() : "";
        if (!apiKey.isEmpty()) {
            validateApiKey(apiKey);
        } else {
            apiKey = userAiKeyRepository.findByUserId(ownerId)
                    .map(this::decryptOrNull).orElse(null);
            if (apiKey == null) {
                return new TestResult(false,
                        "No API key saved yet. Enter your provider API key and test again.",
                        provider.name(), model, 0);
            }
        }
        Resolved resolved = new Resolved(provider, model, baseUrl, apiKey, true);
        long started = System.nanoTime();
        try {
            complete(resolved,
                    "You are a connection test. Reply with JSON only: {\"ok\":true}",
                    "Ping. Reply with {\"ok\":true}.", 0.0, 64);
            long latency = (System.nanoTime() - started) / 1_000_000;
            return new TestResult(true,
                    "Connection OK — " + provider.name() + " model " + model + " responded.",
                    provider.name(), model, latency);
        } catch (AiException e) {
            long latency = (System.nanoTime() - started) / 1_000_000;
            return new TestResult(false, e.getMessage(), provider.name(), model, latency);
        }
    }

    private void checkTestRateLimit(UUID ownerId) {
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(1));
        Deque<Instant> bucket = testBuckets.computeIfAbsent(ownerId, k -> new ArrayDeque<>());
        synchronized (bucket) {
            while (!bucket.isEmpty() && bucket.peekFirst().isBefore(cutoff)) {
                bucket.pollFirst();
            }
            if (bucket.size() >= TEST_RATE_LIMIT_PER_MINUTE) {
                throw new RateLimitExceededException(
                        "Too many connection tests. Please wait a minute and try again.", 60);
            }
            bucket.addLast(Instant.now());
        }
        if (testBuckets.size() > 10000) {
            testBuckets.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    return e.getValue().isEmpty()
                            || e.getValue().peekLast().isBefore(cutoff);
                }
            });
        }
    }

    // ------------------------------------------------------------- wire

    private record ProviderCall(URI uri, Map<String, String> headers, String body) {}

    private ProviderCall buildCall(Resolved r, String systemPrompt, String userPrompt,
                                   Double temperature, Integer maxTokens) {
        double temp = temperature != null ? Math.max(0.0, Math.min(2.0, temperature)) : 0.3;
        int tokens = maxTokens != null ? Math.max(64, Math.min(8192, maxTokens)) : 1024;
        try {
            return switch (r.provider()) {
                case GEMINI -> geminiCall(r, systemPrompt, userPrompt, temp, tokens);
                case OPENAI -> chatCompletionsCall(r,
                        URI.create("https://api.openai.com/v1/chat/completions"),
                        systemPrompt, userPrompt, temp, tokens);
                case OPENROUTER -> chatCompletionsCall(r,
                        URI.create("https://openrouter.ai/api/v1/chat/completions"),
                        systemPrompt, userPrompt, temp, tokens);
                case CUSTOM -> {
                    // Re-validate (incl. DNS) immediately before the call.
                    URI base = ssrfGuard.validateForCall(r.baseUrl());
                    yield chatCompletionsCall(r, customEndpoint(base),
                            systemPrompt, userPrompt, temp, tokens);
                }
                case ANTHROPIC -> anthropicCall(r, systemPrompt, userPrompt, temp, tokens);
            };
        } catch (BadRequestException e) {
            throw e;
        } catch (Exception e) {
            throw AiException.providerError();
        }
    }

    /** baseUrl .../v1 -> .../v1/chat/completions; already-complete URL kept. */
    static URI customEndpoint(URI base) {
        String value = base.toString();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        if (!value.endsWith("/chat/completions")) value = value + "/chat/completions";
        return URI.create(value);
    }

    private ProviderCall geminiCall(Resolved r, String system, String user,
                                    double temp, int tokens) throws Exception {
        String model = AiProviderType.validateModel(AiProviderType.GEMINI, r.model());
        ObjectNode body = objectMapper.createObjectNode();
        body.set("systemInstruction", geminiParts(system));
        ArrayNode contents = body.putArray("contents");
        ObjectNode turn = contents.addObject();
        turn.put("role", "user");
        turn.set("parts", geminiParts(user).get("parts"));
        ObjectNode generation = body.putObject("generationConfig");
        generation.put("temperature", temp);
        generation.put("maxOutputTokens", tokens);
        generation.put("responseMimeType", "application/json");
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("x-goog-api-key", r.apiKey());
        return new ProviderCall(
                URI.create("https://generativelanguage.googleapis.com/v1beta/models/"
                        + model + ":generateContent"),
                headers, objectMapper.writeValueAsString(body));
    }

    private ObjectNode geminiParts(String text) {
        ObjectNode node = objectMapper.createObjectNode();
        node.putArray("parts").addObject().put("text", text != null ? text : "");
        return node;
    }

    private ProviderCall chatCompletionsCall(Resolved r, URI uri, String system,
                                             String user, double temp, int tokens)
            throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", r.model());
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "system").put("content", system != null ? system : "");
        messages.addObject().put("role", "user").put("content", user != null ? user : "");
        body.put("temperature", temp);
        body.put("max_tokens", tokens);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + r.apiKey());
        if (r.provider() == AiProviderType.OPENROUTER) {
            headers.put("X-Title", "Shilp");
        }
        return new ProviderCall(uri, headers, objectMapper.writeValueAsString(body));
    }

    private ProviderCall anthropicCall(Resolved r, String system, String user,
                                       double temp, int tokens) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("model", r.model());
        body.put("max_tokens", tokens);
        body.put("temperature", Math.min(1.0, temp));
        body.put("system", system != null ? system : "");
        ArrayNode messages = body.putArray("messages");
        messages.addObject().put("role", "user").put("content", user != null ? user : "");
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("x-api-key", r.apiKey());
        headers.put("anthropic-version", "2023-06-01");
        return new ProviderCall(URI.create("https://api.anthropic.com/v1/messages"),
                headers, objectMapper.writeValueAsString(body));
    }

    private AiHttpClient.AiHttpResponse send(ProviderCall call) {
        try {
            return httpClient.post(call.uri(), call.headers(), call.body(),
                    Duration.ofSeconds(45));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw AiException.providerError();
        } catch (Exception e) {
            // Class name only: messages may contain the request/headers.
            log.warn("[byok] provider call failed: {}", e.getClass().getSimpleName());
            throw AiException.providerError();
        }
    }

    private AiException providerErrorForStatus(int status) {
        String message = switch (status) {
            case 400 -> "The AI provider rejected the request (check the model name).";
            case 401, 403 -> "The AI provider rejected the API key. Check the key and try again.";
            case 404 -> "The AI provider could not find that model. Check the model name.";
            case 429 -> "The AI provider rate limit was hit. Please try again shortly.";
            default -> "The AI provider could not complete this request. Please try again.";
        };
        return new AiException(HttpStatus.BAD_GATEWAY, "AI_PROVIDER_ERROR", message);
    }

    private AiProvider.AiCompletion parse(AiProviderType provider, String responseBody) {
        try {
            JsonNode root = objectMapper.readTree(responseBody != null ? responseBody : "");
            String text;
            int tokens;
            switch (provider) {
                case GEMINI -> {
                    StringBuilder sb = new StringBuilder();
                    JsonNode parts = root.path("candidates").path(0)
                            .path("content").path("parts");
                    if (parts.isArray()) {
                        for (JsonNode part : parts) sb.append(part.path("text").asText(""));
                    }
                    text = sb.toString();
                    tokens = root.path("usageMetadata").path("totalTokenCount").asInt(0);
                }
                case ANTHROPIC -> {
                    StringBuilder sb = new StringBuilder();
                    JsonNode content = root.path("content");
                    if (content.isArray()) {
                        for (JsonNode block : content) {
                            if ("text".equals(block.path("type").asText(""))) {
                                sb.append(block.path("text").asText(""));
                            }
                        }
                    }
                    text = sb.toString();
                    tokens = root.path("usage").path("input_tokens").asInt(0)
                            + root.path("usage").path("output_tokens").asInt(0);
                }
                default -> {
                    text = root.path("choices").path(0).path("message")
                            .path("content").asText("");
                    tokens = root.path("usage").path("total_tokens").asInt(0);
                }
            }
            if (text == null || text.isBlank()) throw AiException.providerError();
            if (tokens <= 0) tokens = Math.max(1, text.length() / 4);
            return new AiProvider.AiCompletion(text, tokens);
        } catch (AiException e) {
            throw e;
        } catch (Exception e) {
            throw AiException.providerError();
        }
    }
}
