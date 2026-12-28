package com.raviranjan.os.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.AiConfiguration;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.entity.UserAiKey;
import com.raviranjan.os.domain.entity.UserAvatar;
import com.raviranjan.os.dto.ai.AiStudioDtos.KeyRequest;
import com.raviranjan.os.dto.me.MePhase13Dtos.AiConfigDto;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AiConfigurationRepository;
import com.raviranjan.os.repository.AiQueryLogRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.UserAiKeyRepository;
import com.raviranjan.os.repository.UserAvatarRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.security.CredentialEncryptionService;
import com.raviranjan.os.service.AvatarService;
import com.raviranjan.os.service.AvatarUrlResolver;
import com.raviranjan.os.service.MeAiAgentService;
import com.raviranjan.os.service.MeService;
import com.raviranjan.os.service.PortfolioService;
import com.raviranjan.os.service.ai.AiHttpClient;
import com.raviranjan.os.service.ai.AiProvider;
import com.raviranjan.os.service.ai.ByokAiService;
import com.raviranjan.os.service.ai.PortfolioTopicGuard;
import com.raviranjan.os.service.ai.SsrfGuard;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.net.InetAddress;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Phase 20: BYOK provider routing (fake HTTP, no live keys), SSRF guard,
 * off-topic guardrail, avatar table storage/serving/isolation, and
 * key-never-exposed checks.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class Phase20ByokAvatarTest {

    @Mock UserAiKeyRepository userAiKeyRepository;
    @Mock AiConfigurationRepository configRepository;
    @Mock CredentialEncryptionService encryptionService;
    @Mock AiQueryLogRepository queryLogRepository;
    @Mock PortfolioService portfolioService;
    @Mock AiProvider legacyProvider;
    @Mock UserRepository userRepository;
    @Mock ProfileRepository profileRepository;
    @Mock ProjectRepository projectRepository;
    @Mock UserAvatarRepository userAvatarRepository;

    private final UUID owner = UUID.randomUUID();
    private final ObjectMapper mapper = new ObjectMapper();
    private final AtomicReference<URI> lastUri = new AtomicReference<>();
    private final AtomicReference<Map<String, String>> lastHeaders = new AtomicReference<>();
    private final AtomicReference<String> lastBody = new AtomicReference<>();

    private AiHttpClient fakeHttp(int status, String body) {
        return (uri, headers, json, timeout) -> {
            lastUri.set(uri);
            lastHeaders.set(headers);
            lastBody.set(json);
            return new AiHttpClient.AiHttpResponse(status, body);
        };
    }

    private ByokAiService byok(AiHttpClient http, String platformKey) {
        when(encryptionService.encrypt(anyString()))
                .thenAnswer(inv -> "enc:" + inv.getArgument(0));
        when(encryptionService.decrypt(anyString()))
                .thenAnswer(inv -> { String v = inv.getArgument(0); return v != null && v.startsWith("enc:") ? v.substring(4) : v; });
        return new ByokAiService(userAiKeyRepository, configRepository,
                encryptionService, http, new SsrfGuard(), mapper,
                platformKey, "gemini-2.5-flash");
    }

    private void stubStoredKey(String provider, String model, String baseUrl, String rawKey) {
        UserAiKey row = new UserAiKey();
        row.setUserId(owner);
        row.setProvider(provider);
        row.setEncryptedKey("enc:" + rawKey);
        row.setMaskedHint("••••" + rawKey.substring(rawKey.length() - 4));
        when(userAiKeyRepository.findByUserId(owner)).thenReturn(Optional.of(row));
        AiConfiguration config = new AiConfiguration();
        config.setOwnerId(owner);
        config.setEnabled(true);
        config.setSystemPrompt("sys");
        config.setProvider(provider);
        config.setModelName(model);
        config.setBaseUrl(baseUrl);
        when(configRepository.findByOwnerId(owner)).thenReturn(Optional.of(config));
    }

    // ------------------------------------------------------------ routing

    @Test
    void openAiRoutingUsesBearerAndChatCompletions() {
        stubStoredKey("OPENAI", "gpt-4o-mini", null, "sk-test-openai-1234");
        ByokAiService service = byok(fakeHttp(200,
                "{\"choices\":[{\"message\":{\"content\":\"{\\\"answer\\\":\\\"hi\\\"}\"}}],"
                        + "\"usage\":{\"total_tokens\":9}}"), "");
        var resolved = service.resolve(owner).orElseThrow();
        assertTrue(resolved.byok());
        var completion = service.complete(resolved, "sys", "user", 0.3, 512);
        assertEquals("https://api.openai.com/v1/chat/completions", lastUri.get().toString());
        assertEquals("Bearer sk-test-openai-1234", lastHeaders.get().get("Authorization"));
        assertTrue(lastBody.get().contains("\"model\":\"gpt-4o-mini\""));
        assertTrue(completion.text().contains("hi"));
        assertEquals(9, completion.approxTokens());
    }

    @Test
    void anthropicRoutingUsesMessagesApi() {
        stubStoredKey("ANTHROPIC", "claude-3-5-haiku-latest", null, "sk-ant-test-9876");
        ByokAiService service = byok(fakeHttp(200,
                "{\"content\":[{\"type\":\"text\",\"text\":\"hello\"}],"
                        + "\"usage\":{\"input_tokens\":3,\"output_tokens\":2}}"), "");
        var completion = service.complete(service.resolve(owner).orElseThrow(),
                "sys", "user", 0.3, 512);
        assertEquals("https://api.anthropic.com/v1/messages", lastUri.get().toString());
        assertEquals("sk-ant-test-9876", lastHeaders.get().get("x-api-key"));
        assertEquals("2023-06-01", lastHeaders.get().get("anthropic-version"));
        assertEquals("hello", completion.text());
        assertEquals(5, completion.approxTokens());
    }

    @Test
    void openRouterAndCustomAndGeminiRouting() {
        stubStoredKey("OPENROUTER", "openai/gpt-4o-mini", null, "sk-or-test-1111");
        ByokAiService service = byok(fakeHttp(200,
                "{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}"), "");
        service.complete(service.resolve(owner).orElseThrow(), "s", "u", null, null);
        assertEquals("https://openrouter.ai/api/v1/chat/completions",
                lastUri.get().toString());

        stubStoredKey("CUSTOM", "my-model", "https://8.8.8.8/v1", "custom-key-2222");
        service.complete(service.resolve(owner).orElseThrow(), "s", "u", null, null);
        assertEquals("https://8.8.8.8/v1/chat/completions", lastUri.get().toString());
        assertEquals("Bearer custom-key-2222", lastHeaders.get().get("Authorization"));

        stubStoredKey("GEMINI", "gemini-2.5-flash", null, "AIza-test-3333");
        ByokAiService gemini = byok(fakeHttp(200,
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ok\"}]}}]}"), "");
        gemini.complete(gemini.resolve(owner).orElseThrow(), "s", "u", null, null);
        assertTrue(lastUri.get().toString().contains(
                "generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"));
        assertEquals("AIza-test-3333", lastHeaders.get().get("x-goog-api-key"));
        assertFalse(lastUri.get().toString().contains("AIza-test-3333"));
    }

    @Test
    void platformFallbackAndNotConfigured() {
        when(userAiKeyRepository.findByUserId(owner)).thenReturn(Optional.empty());
        ByokAiService withPlatform = byok(fakeHttp(200, "{}"), "platform-key-4444");
        var resolved = withPlatform.resolve(owner).orElseThrow();
        assertFalse(resolved.byok());
        assertEquals("GEMINI", resolved.provider().name());

        ByokAiService noPlatform = byok(fakeHttp(200, "{}"), "");
        assertTrue(noPlatform.resolve(owner).isEmpty());
    }

    @Test
    void saveKeyEncryptsAndReturnsOnlyMasked() {
        when(userAiKeyRepository.findByUserId(owner)).thenReturn(Optional.empty());
        when(configRepository.findByOwnerId(owner)).thenReturn(Optional.empty());
        when(configRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userAiKeyRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        ByokAiService service = byok(fakeHttp(200, "{}"), "");
        String masked = service.saveKeyAndSelection(owner, "OPENAI", "gpt-4o",
                null, "sk-secret-value-7777");
        assertEquals("••••7777", masked);
        assertFalse(masked.contains("secret"));
        var captor = org.mockito.ArgumentCaptor.forClass(UserAiKey.class);
        verify(userAiKeyRepository).save(captor.capture());
        assertEquals("enc:sk-secret-value-7777", captor.getValue().getEncryptedKey());
        assertEquals("OPENAI", captor.getValue().getProvider());
    }

    @Test
    void testConnectionHonestFailureWithoutKeyLeak() {
        when(userAiKeyRepository.findByUserId(owner)).thenReturn(Optional.empty());
        when(configRepository.findByOwnerId(owner)).thenReturn(Optional.empty());
        ByokAiService service = byok(fakeHttp(401, "{\"error\":\"bad key sk-secret\"}"), "");
        var result = service.testConnection(owner, "OPENAI", "gpt-4o-mini",
                null, "sk-secret-value-7777");
        assertFalse(result.ok());
        assertTrue(result.message().contains("rejected the API key"));
        assertFalse(result.message().contains("sk-secret"));
    }

    @Test
    void apiKeyIsWriteOnlyInDtoSerialization() throws Exception {
        AiConfigDto dto = new AiConfigDto(true, "sys", "gpt-4o", 0.3, 1024,
                "OPENAI", "gpt-4o", null, true, true, "••••7777", "••••7777",
                false, "sk-secret-value-7777", null);
        String json = mapper.writeValueAsString(dto);
        assertFalse(json.contains("sk-secret-value-7777"));
        assertTrue(json.contains("••••7777"));
        String keyJson = mapper.writeValueAsString(
                new KeyRequest("sk-secret-value-7777", "OPENAI", "gpt-4o", null));
        assertFalse(keyJson.contains("sk-secret-value-7777"));
    }

    // ------------------------------------------------------------ SSRF

    @Test
    void ssrfGuardBlocksPrivateMetadataAndHttp() {
        SsrfGuard guard = new SsrfGuard();
        for (String bad : List.of(
                "http://api.example.com/v1",
                "https://localhost/v1",
                "https://127.0.0.1/v1",
                "https://10.0.0.5/v1",
                "https://192.168.1.10/v1",
                "https://172.16.0.9/v1",
                "https://169.254.169.254/latest/meta-data",
                "https://[::1]/v1",
                "https://[fd00::1]/v1",
                "https://user:pass@8.8.8.8/v1",
                "https://8.8.8.8/v1?x=1")) {
            assertThrows(BadRequestException.class,
                    () -> guard.validateBaseUrl(bad), bad);
        }
        assertEquals("https://8.8.8.8/v1", guard.validateBaseUrl("https://8.8.8.8/v1/"));
    }

    @Test
    void ssrfGuardBlocksHostnameResolvingToPrivate() throws Exception {
        SsrfGuard rebinding = new SsrfGuard(host ->
                new InetAddress[]{addr("169.254.169.254")});
        assertThrows(BadRequestException.class,
                () -> rebinding.validateBaseUrl("https://evil.example.com/v1"));
        SsrfGuard publicHost = new SsrfGuard(host ->
                new InetAddress[]{addr("8.8.4.4")});
        assertEquals("https://api.example.com/v1",
                publicHost.validateBaseUrl("https://api.example.com/v1"));
    }

    private static InetAddress addr(String ip) {
        try {
            return InetAddress.getByName(ip);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------ topic guard

    private PublicPortfolioDto snapshot() {
        return new PublicPortfolioDto("alice", "showcase-default", Map.of(), Instant.now(),
                new PublicPortfolioDto.Profile("Alice A", "Backend dev", "Builds APIs",
                        null, "Berlin", null, true, null),
                List.of(new PublicPortfolioDto.Project("alpha", "AlphaAPI", "summary",
                        "desc", "BACKEND", null, null, null, true, 0)),
                List.of(), List.of(),
                List.of(new PublicPortfolioDto.Skill("React", "Frontend", null, null,
                        80, false, 0, java.math.BigDecimal.valueOf(2))),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), "main", "Main");
    }

    @Test
    void topicGuardAllowsPortfolioAndRefusesGeneral() {
        var snap = snapshot();
        for (String ok : List.of(
                "What projects has Alice built?",
                "Explain the AlphaAPI project",
                "What are her skills?",
                "Does she know React?",
                "Is she available for hire?",
                "How can I contact her?",
                "Tell me about her experience",
                "hi", "tell me more")) {
            assertTrue(PortfolioTopicGuard.isOnTopic(ok, snap, false), ok);
        }
        for (String bad : List.of(
                "What is 2+2?",
                "What is the capital of France?",
                "Write a python function to sort a list",
                "What's the weather today?",
                "Tell me a joke",
                "Who is the president of India?",
                "What is React?",
                "Explain quantum physics")) {
            assertFalse(PortfolioTopicGuard.isOnTopic(bad, snap, false), bad);
        }
    }

    @Test
    void chatRefusesOffTopicWithoutProviderCall() {
        when(legacyProvider.model()).thenReturn("gemini-2.5-flash");
        when(portfolioService.publishedSnapshot("alice")).thenReturn(
                new PortfolioService.PublishedSnapshot(owner, "alice", snapshot()));
        when(configRepository.findByOwnerId(owner)).thenReturn(Optional.empty());
        MeAiAgentService service = new MeAiAgentService(configRepository,
                queryLogRepository, userAiKeyRepository, encryptionService,
                portfolioService, legacyProvider, mapper);
        var result = service.chat("alice", "What is 2+2?", "1.2.3.4");
        assertTrue(result.available());
        assertTrue(result.answer().contains("only answer questions about Alice"));
        verify(legacyProvider, never())
                .complete(any(), anyString(), anyString(), any(), any(), any());
    }

    // ------------------------------------------------------------ avatar

    private static byte[] pngBytes() {
        return new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 1};
    }

    private Profile profileOf(UUID id) {
        Profile profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(id);
        profile.setFullName("Alice A");
        profile.setHeadline("Dev");
        profile.setBio("");
        return profile;
    }

    private User userOf(UUID id, String username) {
        User user = new User();
        user.setId(id);
        user.setUsername(username);
        return user;
    }

    @Test
    void avatarUploadStoresBytesAndReturnsAbsoluteUrl() {
        Profile profile = profileOf(owner);
        when(profileRepository.findByOwnerId(owner)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(owner)).thenReturn(Optional.of(userOf(owner, "alice")));
        AtomicReference<UserAvatar> stored = new AtomicReference<>();
        when(userAvatarRepository.findByOwnerId(owner))
                .thenAnswer(inv -> Optional.ofNullable(stored.get()));
        when(userAvatarRepository.save(any())).thenAnswer(inv -> {
            UserAvatar row = inv.getArgument(0);
            row.setUpdatedAt(Instant.now());
            stored.set(row);
            return row;
        });
        MeService service = new MeService(userRepository, profileRepository,
                projectRepository, null, userAvatarRepository,
                new AvatarUrlResolver("https://api.example.com"));
        var dto = service.uploadAvatar(owner, pngBytes(), "image/png");
        assertTrue(dto.getAvatarUrl().startsWith(
                "https://api.example.com/api/v1/public/u/alice/avatar?v="));
        assertEquals("image/png", stored.get().getContentType());
        // Profile row itself never holds the image (no V18 widening needed).
        assertEquals(null, profile.getAvatarUrl());
        // Delete removes the row.
        service.deleteAvatar(owner);
        verify(userAvatarRepository).deleteByOwnerId(owner);
    }

    @Test
    void avatarUploadValidationAndDataUrlFallback() {
        Profile profile = profileOf(owner);
        when(profileRepository.findByOwnerId(owner)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(owner)).thenReturn(Optional.of(userOf(owner, "alice")));
        AtomicReference<UserAvatar> stored = new AtomicReference<>();
        when(userAvatarRepository.findByOwnerId(owner))
                .thenAnswer(inv -> Optional.ofNullable(stored.get()));
        when(userAvatarRepository.save(any())).thenAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return inv.getArgument(0);
        });
        // No public base URL configured -> data URL fallback still renders.
        MeService service = new MeService(userRepository, profileRepository,
                projectRepository, null, userAvatarRepository,
                new AvatarUrlResolver(""));
        assertThrows(BadRequestException.class,
                () -> service.uploadAvatar(owner, pngBytes(), "image/jpeg"));
        assertThrows(BadRequestException.class, () -> service.uploadAvatar(owner,
                new byte[]{'G', 'I', 'F', '8', '9', 'a'}, "image/gif"));
        var dto = service.uploadAvatar(owner, pngBytes(), "image/png");
        assertTrue(dto.getAvatarUrl().startsWith("data:image/png;base64,"));
    }

    @Test
    void avatarServingIsolationAndLegacyFallback() {
        UUID bob = UUID.randomUUID();
        when(userRepository.findByUsernameIgnoreCase("alice"))
                .thenReturn(Optional.of(userOf(owner, "alice")));
        when(userRepository.findByUsernameIgnoreCase("bob"))
                .thenReturn(Optional.of(userOf(bob, "bob")));
        UserAvatar aliceAvatar = new UserAvatar();
        aliceAvatar.setOwnerId(owner);
        aliceAvatar.setContentType("image/png");
        aliceAvatar.setImageData(pngBytes());
        when(userAvatarRepository.findByOwnerId(owner)).thenReturn(Optional.of(aliceAvatar));
        when(userAvatarRepository.findByOwnerId(bob)).thenReturn(Optional.empty());
        Profile bobProfile = profileOf(bob);
        bobProfile.setAvatarUrl("https://example.com/bob.png");
        when(profileRepository.findByOwnerId(bob)).thenReturn(Optional.of(bobProfile));
        AvatarService service = new AvatarService(userRepository,
                userAvatarRepository, profileRepository);
        assertEquals("image/png", service.byUsername("alice").contentType());
        // Bob has only an external URL: nothing to serve, and never Alice's bytes.
        assertThrows(ResourceNotFoundException.class, () -> service.byUsername("bob"));
        assertThrows(ResourceNotFoundException.class, () -> service.byUsername("ghost"));

        // Legacy data URL on the profile row is still served.
        bobProfile.setAvatarUrl("data:image/png;base64,"
                + java.util.Base64.getEncoder().encodeToString(pngBytes()));
        assertEquals("image/png", service.byUsername("bob").contentType());
    }

    @Test
    void avatarUrlSchemeValidationBlocksJavascript() {
        assertThrows(BadRequestException.class,
                () -> MeService.validateAvatarUrl("javascript:alert(1)"));
        assertEquals("https://example.com/a.png",
                MeService.validateAvatarUrl("https://example.com/a.png"));
    }
}
