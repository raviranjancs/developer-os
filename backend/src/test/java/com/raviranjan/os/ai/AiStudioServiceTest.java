package com.raviranjan.os.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.controller.MeAiController;
import com.raviranjan.os.domain.entity.AiUsageLog;
import com.raviranjan.os.domain.entity.AuditLog;
import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.Subscription;
import com.raviranjan.os.domain.entity.UserAiKey;
import com.raviranjan.os.domain.enums.BillingEnums.SubscriptionStatus;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.dto.ai.AiStudioDtos.ApplyRequest;
import com.raviranjan.os.dto.ai.AiStudioDtos.GenerateRequest;
import com.raviranjan.os.dto.ai.AiStudioDtos.GenerateResponse;
import com.raviranjan.os.dto.ai.AiStudioDtos.UsageDto;
import com.raviranjan.os.dto.me.MeProfileDto;
import com.raviranjan.os.exception.AiException;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AiUsageLogRepository;
import com.raviranjan.os.repository.AuditLogRepository;
import com.raviranjan.os.repository.EducationRepository;
import com.raviranjan.os.repository.ExperienceRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.SkillRepository;
import com.raviranjan.os.repository.SubscriptionRepository;
import com.raviranjan.os.repository.UserAiKeyRepository;
import com.raviranjan.os.security.CredentialEncryptionService;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.AiStudioService;
import com.raviranjan.os.service.MeService;
import com.raviranjan.os.service.ai.AiProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Phase 7 AI Studio: quotas, BYOK, isolation, review, apply. Provider mocked. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AiStudioServiceTest {

    @Mock AiProvider provider;
    @Mock UserAiKeyRepository userAiKeyRepository;
    @Mock AiUsageLogRepository usageLogRepository;
    @Mock ProfileRepository profileRepository;
    @Mock ProjectRepository projectRepository;
    @Mock SkillRepository skillRepository;
    @Mock ExperienceRepository experienceRepository;
    @Mock EducationRepository educationRepository;
    @Mock PortfolioRepository portfolioRepository;
    @Mock SubscriptionRepository subscriptionRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock CredentialEncryptionService encryptionService;
    @Mock MeService meService;

    private AiStudioService service;
    private final UUID owner = UUID.randomUUID();
    private Profile profile;

    @BeforeEach
    void setUp() {
        service = new AiStudioService(provider, userAiKeyRepository, usageLogRepository,
                profileRepository, projectRepository, skillRepository, experienceRepository,
                educationRepository, portfolioRepository, subscriptionRepository,
                auditLogRepository, encryptionService, meService, new ObjectMapper(),
                10, 100, 100, 1000, 10);
        profile = new Profile();
        profile.setOwnerId(owner);
        profile.setFullName("Test User");
        profile.setHeadline("Backend developer");
        profile.setBio("x".repeat(150));
        when(provider.providerKey()).thenReturn("gemini");
        when(provider.model()).thenReturn("gemini-2.5-flash");
        when(provider.platformConfigured()).thenReturn(true);
        when(userAiKeyRepository.findByUserId(owner)).thenReturn(Optional.empty());
        when(profileRepository.findByOwnerId(owner)).thenReturn(Optional.of(profile));
        when(skillRepository.findByOwnerIdOrderByDisplayOrderAscNameAsc(owner))
                .thenReturn(List.of());
        when(experienceRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(owner))
                .thenReturn(List.of());
        when(educationRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(owner))
                .thenReturn(List.of());
        when(projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(owner))
                .thenReturn(List.of());
        when(subscriptionRepository.findByUserIdOrderByCreatedAtDesc(owner))
                .thenReturn(List.of());
        when(usageLogRepository.countByUserIdAndByokFalseAndStatusAndCreatedAtGreaterThanEqual(
                eq(owner), eq("SUCCESS"), any())).thenReturn(0L);
        when(usageLogRepository.countByUserIdAndCreatedAtGreaterThanEqual(eq(owner), any()))
                .thenReturn(0L);
        when(provider.complete(any(), anyString(), anyString()))
                .thenReturn(new AiProvider.AiCompletion(
                        "{\"suggestions\":[{\"title\":\"A\",\"text\":\"First\"},"
                                + "{\"title\":\"B\",\"text\":\"Second\"}]}", 42));
    }

    @Test
    void disabledPlatformAndNoByokReturns503() {
        when(provider.platformConfigured()).thenReturn(false);
        AiException ex = assertThrows(AiException.class,
                () -> service.generate(owner, "bio-writer", null));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertEquals("AI_NOT_CONFIGURED", ex.getCode());
        verify(provider, never()).complete(any(), anyString(), anyString());
        assertFalse(service.usage(owner).configured());
    }

    @Test
    void dailyLimitReturns429BeforeProviderCall() {
        when(usageLogRepository.countByUserIdAndByokFalseAndStatusAndCreatedAtGreaterThanEqual(
                eq(owner), eq("SUCCESS"), any())).thenReturn(10L);
        AiException ex = assertThrows(AiException.class,
                () -> service.generate(owner, "bio-writer", null));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatus());
        assertEquals("AI_LIMIT_REACHED", ex.getCode());
        verify(provider, never()).complete(any(), anyString(), anyString());
    }

    @Test
    void rateLimitReturns429() {
        when(usageLogRepository.countByUserIdAndCreatedAtGreaterThanEqual(eq(owner), any()))
                .thenReturn(10L);
        AiException ex = assertThrows(AiException.class,
                () -> service.generate(owner, "bio-writer", null));
        assertEquals("AI_LIMIT_REACHED", ex.getCode());
        verify(provider, never()).complete(any(), anyString(), anyString());
    }

    @Test
    void byokStoredEncryptedMaskedAndNeverReturned() {
        String rawKey = "AIzaSyTestKey1234567890abcd";
        when(encryptionService.encrypt(rawKey)).thenReturn("ciphertext-blob");
        ArgumentCaptor<UserAiKey> captor = ArgumentCaptor.forClass(UserAiKey.class);
        when(userAiKeyRepository.save(captor.capture()))
                .thenAnswer(inv -> inv.getArgument(0));
        when(userAiKeyRepository.findByUserId(owner)).thenAnswer(inv ->
                captor.getAllValues().isEmpty() ? Optional.empty()
                        : Optional.of(captor.getValue()));

        UsageDto usage = service.putKey(owner, "tester", rawKey);
        assertTrue(usage.byokConfigured());
        assertEquals("••••abcd", usage.byokMasked());
        assertFalse(usage.toString().contains(rawKey));
        assertEquals("ciphertext-blob", captor.getValue().getEncryptedKey());
        assertFalse(captor.getValue().getEncryptedKey().contains(rawKey));

        service.deleteKey(owner, "tester");
        verify(userAiKeyRepository).deleteByUserId(owner);
    }

    @Test
    void byokBypassesPlatformLimitAndIsLoggedAsByok() {
        UserAiKey row = new UserAiKey();
        row.setUserId(owner);
        row.setEncryptedKey("ciphertext-blob");
        row.setMaskedHint("••••abcd");
        when(userAiKeyRepository.findByUserId(owner)).thenReturn(Optional.of(row));
        when(encryptionService.decrypt("ciphertext-blob")).thenReturn("user-key");
        when(usageLogRepository.countByUserIdAndByokFalseAndStatusAndCreatedAtGreaterThanEqual(
                eq(owner), eq("SUCCESS"), any())).thenReturn(10L);

        GenerateResponse response = service.generate(owner, "bio-writer", null);
        assertEquals(2, response.suggestions().size());
        assertTrue(response.usage().byok());
        verify(provider).complete(eq("user-key"), anyString(), anyString());
        ArgumentCaptor<AiUsageLog> logCaptor = ArgumentCaptor.forClass(AiUsageLog.class);
        verify(usageLogRepository).save(logCaptor.capture());
        assertTrue(logCaptor.getValue().isByok());
        assertEquals("SUCCESS", logCaptor.getValue().getStatus());
        assertEquals(42, logCaptor.getValue().getApproxTokens());
    }

    @Test
    void crossUserProjectIs404() {
        UUID otherProject = UUID.randomUUID();
        when(projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(otherProject, owner))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.generate(owner,
                "project-description", new GenerateRequest(otherProject, null, null)));
        verify(provider, never()).complete(any(), anyString(), anyString());
    }

    @Test
    void generationDoesNotMutateContent() {
        String bioBefore = profile.getBio();
        String headlineBefore = profile.getHeadline();
        service.generate(owner, "headline-generator", null);
        assertEquals(bioBefore, profile.getBio());
        assertEquals(headlineBefore, profile.getHeadline());
        verify(profileRepository, never()).save(any());
        verify(meService, never()).updateProfile(any(), any());
    }

    @Test
    void fencedAndPlainTextResponsesParseDefensively() {
        when(provider.complete(any(), anyString(), anyString()))
                .thenReturn(new AiProvider.AiCompletion(
                        "```json\n{\"suggestions\":[{\"title\":\"T\",\"text\":\"Hello\"}]}\n```", 5))
                .thenReturn(new AiProvider.AiCompletion("Just a plain headline", 5));
        assertEquals("Hello",
                service.generate(owner, "headline-generator", null).suggestions().get(0).text());
        assertEquals("Just a plain headline",
                service.generate(owner, "headline-generator", null).suggestions().get(0).text());
    }

    @Test
    void providerErrorIs502AndLogged() {
        when(provider.complete(any(), anyString(), anyString()))
                .thenThrow(AiException.providerError());
        AiException ex = assertThrows(AiException.class,
                () -> service.generate(owner, "bio-writer", null));
        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
        assertEquals("AI_PROVIDER_ERROR", ex.getCode());
        ArgumentCaptor<AiUsageLog> captor = ArgumentCaptor.forClass(AiUsageLog.class);
        verify(usageLogRepository).save(captor.capture());
        assertEquals("ERROR", captor.getValue().getStatus());
    }

    @Test
    void deterministicReviewScoreAndDisabledReviewStill200() {
        // headline 15 + bio 20 pass; avatar/location fail; 1 described
        // project 15+10; skills 3 fail; experience 1 pass 5; education 0
        // fail; unpublished fail => 65.
        Project project = new Project();
        project.setTitle("Demo");
        project.setFullDescription("y".repeat(120));
        when(projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(owner))
                .thenReturn(List.of(project));
        when(skillRepository.countByOwnerId(owner)).thenReturn(3L);
        when(experienceRepository.countByOwnerId(owner)).thenReturn(1L);
        when(educationRepository.countByOwnerId(owner)).thenReturn(0L);
        Portfolio portfolio = new Portfolio();
        portfolio.setStatus(PortfolioStatus.DRAFT);
        when(portfolioRepository.findFirstByOwnerIdOrderByIsDefaultDescCreatedAtAsc(owner)).thenReturn(Optional.of(portfolio));

        GenerateResponse withAi = service.generate(owner, "portfolio-review", null);
        assertEquals(65, withAi.review().score());
        assertEquals(10, withAi.review().checks().size());
        assertFalse(withAi.suggestions().isEmpty());

        when(provider.platformConfigured()).thenReturn(false);
        GenerateResponse withoutAi = service.generate(owner, "portfolio-review", null);
        assertEquals(65, withoutAi.review().score());
        assertTrue(withoutAi.suggestions().isEmpty());
        assertEquals(Boolean.FALSE, withoutAi.configured());
    }

    @Test
    void proPlanGetsProLimits() {
        Subscription sub = new Subscription();
        sub.setUserId(owner);
        sub.setPlanKey("pro-monthly");
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setCurrentPeriodEnd(Instant.now().plus(20, ChronoUnit.DAYS));
        when(subscriptionRepository.findByUserIdOrderByCreatedAtDesc(owner))
                .thenReturn(List.of(sub));
        UsageDto usage = service.usage(owner);
        assertEquals("pro", usage.plan());
        assertEquals(100, usage.limitToday());
        assertEquals(1000, usage.limitThisMonth());
        assertEquals(6, usage.features().size());
    }

    @Test
    void applyAllowlistValidationAndAudit() {
        MeProfileDto updated = new MeProfileDto();
        updated.setHeadline("New headline");
        when(meService.updateProfile(eq(owner), any())).thenReturn(updated);

        MeProfileDto result = service.apply(owner, "tester",
                new ApplyRequest("headline", "New headline"));
        assertEquals("New headline", result.getHeadline());
        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertEquals("AI_APPLY", captor.getValue().getAction());
        assertFalse(captor.getValue().getNewState().contains("New headline"));

        assertThrows(BadRequestException.class, () -> service.apply(owner, "tester",
                new ApplyRequest("email", "a@b.example")));
        assertThrows(BadRequestException.class, () -> service.apply(owner, "tester",
                new ApplyRequest("bio", "x".repeat(5001))));
        assertThrows(BadRequestException.class, () -> service.apply(owner, "tester",
                new ApplyRequest("headline", "  ")));
    }

    @Test
    void unknownFeatureRejected() {
        assertThrows(BadRequestException.class,
                () -> service.generate(owner, "write-anything", null));
    }

    @Test
    void unauthenticatedAndAdminRejectedByController() {
        MeAiController controller = new MeAiController(service);
        assertThrows(AccessDeniedException.class, () -> controller.usage(null));
        assertThrows(AccessDeniedException.class, () -> controller.generate(
                "bio-writer", null,
                new UsernamePasswordAuthenticationToken("anonymous", null)));
        UserPrincipal admin = new UserPrincipal(UUID.randomUUID(), "admin", "a@b.example",
                "x", true, UserPrincipal.TYPE_ADMIN,
                List.of(new SimpleGrantedAuthority("ROLE_SUPER_ADMIN")));
        assertThrows(AccessDeniedException.class, () -> controller.usage(
                new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities())));
    }
}
