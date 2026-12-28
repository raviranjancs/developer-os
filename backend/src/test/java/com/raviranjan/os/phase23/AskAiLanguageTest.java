package com.raviranjan.os.phase23;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.enums.AiReplyLanguage;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AiConfigurationRepository;
import com.raviranjan.os.repository.AiQueryLogRepository;
import com.raviranjan.os.repository.UserAiKeyRepository;
import com.raviranjan.os.security.CredentialEncryptionService;
import com.raviranjan.os.service.MeAiAgentService;
import com.raviranjan.os.service.PortfolioService;
import com.raviranjan.os.service.ai.AiProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Phase 23 Ask-AI reply language: prompt instruction + guard unchanged. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AskAiLanguageTest {

    @Mock AiConfigurationRepository configRepository;
    @Mock AiQueryLogRepository queryLogRepository;
    @Mock UserAiKeyRepository userAiKeyRepository;
    @Mock CredentialEncryptionService encryptionService;
    @Mock PortfolioService portfolioService;
    @Mock AiProvider aiProvider;

    final UUID aliceId = UUID.randomUUID();
    MeAiAgentService service;

    @BeforeEach
    void setUp() {
        when(aiProvider.model()).thenReturn("gemini-2.5-flash");
        service = new MeAiAgentService(configRepository, queryLogRepository,
                userAiKeyRepository, encryptionService, portfolioService,
                aiProvider, new ObjectMapper());
        PublicPortfolioDto payload = new PublicPortfolioDto(
                "alice", "showcase-default", Map.of(), Instant.now(),
                new PublicPortfolioDto.Profile("Alice A", "Backend dev",
                        "Builds APIs", null, "Berlin", null, true, null),
                List.of(new PublicPortfolioDto.Project("alpha", "AlphaAPI",
                        "Alice project summary", "Full desc", "BACKEND",
                        null, null, null, true, 0)),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), "main", "Main portfolio");
        when(portfolioService.publishedSnapshot("alice")).thenReturn(
                new PortfolioService.PublishedSnapshot(aliceId, "alice", payload));
        when(configRepository.findByOwnerId(aliceId)).thenReturn(Optional.empty());
        when(userAiKeyRepository.findByUserId(aliceId)).thenReturn(Optional.empty());
        when(aiProvider.platformConfigured()).thenReturn(true);
        when(aiProvider.complete(isNull(), anyString(), anyString(), any(), any(), any()))
                .thenReturn(new AiProvider.AiCompletion(
                        "{\"answer\":\"Alice built AlphaAPI.\"}", 42));
    }

    @Test
    void languageParsing() {
        assertEquals(AiReplyLanguage.EN, AiReplyLanguage.parse(null).orElseThrow());
        assertEquals(AiReplyLanguage.EN, AiReplyLanguage.parse("en").orElseThrow());
        assertEquals(AiReplyLanguage.HI, AiReplyLanguage.parse("HI").orElseThrow());
        assertEquals(AiReplyLanguage.HINGLISH,
                AiReplyLanguage.parse("hinglish").orElseThrow());
        assertTrue(AiReplyLanguage.parse("fr").isEmpty());
    }

    @Test
    void hinglishAndHindiInstructionsReachPromptGuardIntact() {
        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class);

        var hinglish = service.chat("alice", "What has Alice built?",
                "1.2.3.4", List.of(), "hinglish");
        assertTrue(hinglish.available());
        verify(aiProvider).complete(isNull(), system.capture(), anyString(),
                any(), any(), any());
        assertTrue(system.getValue().contains("Reply in Hinglish"));
        assertTrue(system.getValue().contains("Roman (Latin) script"));
        assertTrue(system.getValue().contains(
                "You ONLY answer questions about this portfolio owner"),
                "portfolio-only guard must be unchanged");

        reset(aiProvider);
        when(aiProvider.model()).thenReturn("gemini-2.5-flash");
        when(aiProvider.platformConfigured()).thenReturn(true);
        when(aiProvider.complete(isNull(), anyString(), anyString(), any(), any(), any()))
                .thenReturn(new AiProvider.AiCompletion("{\"answer\":\"ok\"}", 1));
        service.chat("alice", "What has Alice built?", "1.2.3.5", List.of(), "hi");
        verify(aiProvider).complete(isNull(), system.capture(), anyString(),
                any(), any(), any());
        assertTrue(system.getValue().contains("Reply in Hindi"));
        assertTrue(system.getValue().contains("Devanagari"));
    }

    @Test
    void invalidLanguageIs400ButUnpublishedStays404() {
        assertThrows(BadRequestException.class, () -> service.chat(
                "alice", "What has Alice built?", "1.2.3.4", List.of(), "fr"));
        when(portfolioService.publishedSnapshot("ghost"))
                .thenThrow(new ResourceNotFoundException("Portfolio not found"));
        assertThrows(ResourceNotFoundException.class, () -> service.chat(
                "ghost", "hi", "1.2.3.4", List.of(), "fr"),
                "404 wins over a bad language value, like the contact endpoint");
    }

    @Test
    void offTopicRefusalIsLocalized() {
        var result = service.chat("alice", "What is 2+2?",
                "1.2.3.4", List.of(), "hinglish");
        assertTrue(result.available());
        assertTrue(result.answer().startsWith("Main sirf Alice ke portfolio"),
                result.answer());
        verify(aiProvider, never()).complete(any(), any(), any(), any(), any(), any());
    }
}
