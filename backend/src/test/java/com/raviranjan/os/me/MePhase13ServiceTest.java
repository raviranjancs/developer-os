package com.raviranjan.os.me;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.AiConfiguration;
import com.raviranjan.os.domain.entity.AuditLog;
import com.raviranjan.os.domain.entity.EmailVerificationToken;
import com.raviranjan.os.domain.entity.HomepageSection;
import com.raviranjan.os.domain.entity.IntegrationAccount;
import com.raviranjan.os.domain.entity.Notification;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.SiteSetting;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ProviderType;
import com.raviranjan.os.dto.me.MePhase13Dtos.AiConfigDto;
import com.raviranjan.os.dto.me.MePhase13Dtos.HomepageSectionUpdate;
import com.raviranjan.os.dto.me.MeProfileDto;
import com.raviranjan.os.dto.project.MilestoneDto;
import com.raviranjan.os.dto.project.TaskDto;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AdminUserRepository;
import com.raviranjan.os.repository.AiConfigurationRepository;
import com.raviranjan.os.repository.AiQueryLogRepository;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.AuditLogRepository;
import com.raviranjan.os.repository.ContributionStoryRepository;
import com.raviranjan.os.repository.DsaNoteRepository;
import com.raviranjan.os.repository.DsaProblemRepository;
import com.raviranjan.os.repository.EmailVerificationTokenRepository;
import com.raviranjan.os.repository.HomepageSectionRepository;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.repository.LabExperimentRepository;
import com.raviranjan.os.repository.NotificationRepository;
import com.raviranjan.os.repository.PasswordResetTokenRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.ProjectChangelogRepository;
import com.raviranjan.os.repository.ProjectDecisionRepository;
import com.raviranjan.os.repository.ProjectMilestoneRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.ProjectTaskRepository;
import com.raviranjan.os.repository.ResearchRepository;
import com.raviranjan.os.repository.RoleRepository;
import com.raviranjan.os.repository.SiteSettingRepository;
import com.raviranjan.os.repository.UserAiKeyRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.security.CredentialEncryptionService;
import com.raviranjan.os.service.AuthMailService;
import com.raviranjan.os.service.MeAiAgentService;
import com.raviranjan.os.service.MeModulesService;
import com.raviranjan.os.service.MeProjectSubresourcesService;
import com.raviranjan.os.service.MeService;
import com.raviranjan.os.service.MeSiteService;
import com.raviranjan.os.service.OwnerNotificationService;
import com.raviranjan.os.service.PortfolioService;
import com.raviranjan.os.service.SessionService;
import com.raviranjan.os.service.UserAccountService;
import com.raviranjan.os.service.ai.AiProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Phase 13 owner-scoped services: notifications/audit isolation,
 * homepage sections + site settings key suffixing, avatar validation,
 * AI agent unavailable/grounding/isolation, account username +
 * resend-verification, project sub-resource isolation, integration
 * sync honesty. Service-level Mockito style like the other /me tests.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MePhase13ServiceTest {

    @Mock NotificationRepository notificationRepository;
    @Mock AuditLogRepository auditLogRepository;
    @Mock HomepageSectionRepository sectionRepository;
    @Mock SiteSettingRepository settingRepository;
    @Mock UserRepository userRepository;
    @Mock ProfileRepository profileRepository;
    @Mock ProjectRepository projectRepository;
    @Mock AiConfigurationRepository aiConfigRepository;
    @Mock AiQueryLogRepository aiQueryLogRepository;
    @Mock UserAiKeyRepository userAiKeyRepository;
    @Mock CredentialEncryptionService encryptionService;
    @Mock PortfolioService portfolioService;
    @Mock AiProvider aiProvider;
    @Mock AdminUserRepository adminUserRepository;
    @Mock RoleRepository roleRepository;
    @Mock PasswordResetTokenRepository resetTokenRepository;
    @Mock EmailVerificationTokenRepository verificationTokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AuthMailService mailService;
    @Mock SessionService sessionService;
    @Mock ProjectMilestoneRepository milestoneRepository;
    @Mock ProjectTaskRepository taskRepository;
    @Mock ProjectDecisionRepository decisionRepository;
    @Mock ProjectChangelogRepository changelogRepository;
    @Mock ArticleRepository articleRepository;
    @Mock LabExperimentRepository labRepository;
    @Mock ResearchRepository researchRepository;
    @Mock DsaProblemRepository dsaProblemRepository;
    @Mock DsaNoteRepository dsaNoteRepository;
    @Mock ContributionStoryRepository storyRepository;
    @Mock IntegrationAccountRepository integrationRepository;

    UUID aliceId;
    UUID bobId;
    User alice;

    @BeforeEach
    void setUp() {
        aliceId = UUID.randomUUID();
        bobId = UUID.randomUUID();
        alice = new User();
        alice.setId(aliceId);
        alice.setUsername("alice");
        alice.setEmail("alice@example.com");
        alice.setPasswordHash("hash");
    }

    // ------------------------------------------------------------ notifications

    @Test
    void notificationsAreOwnerScopedAndCrossUserIs404() {
        OwnerNotificationService service =
                new OwnerNotificationService(notificationRepository, auditLogRepository);
        UUID notificationId = UUID.randomUUID();
        Notification own = new Notification();
        own.setId(notificationId);
        own.setOwnerId(aliceId);
        own.setTitle("New contact inquiry");
        own.setMessage("From Sam");
        when(notificationRepository.findByOwnerIdOrderByCreatedAtDesc(aliceId))
                .thenReturn(List.of(own));
        when(notificationRepository.findByIdAndOwnerId(notificationId, aliceId))
                .thenReturn(Optional.of(own));
        when(notificationRepository.findByIdAndOwnerId(notificationId, bobId))
                .thenReturn(Optional.empty());
        when(notificationRepository.countByOwnerIdAndReadFalse(aliceId)).thenReturn(1L);

        assertEquals(1, service.list(aliceId, false).size());
        assertEquals("New contact inquiry", service.list(aliceId, false).get(0).title());
        assertEquals(1L, service.unreadCount(aliceId));
        assertTrue(service.markRead(aliceId, notificationId).read());

        // Bob cannot read-mark or delete Alice's notification: 404.
        assertThrows(ResourceNotFoundException.class,
                () -> service.markRead(bobId, notificationId));
        assertThrows(ResourceNotFoundException.class,
                () -> service.delete(bobId, notificationId));
        verify(notificationRepository, never()).delete(any());
    }

    @Test
    void auditLogsAreScopedToOwnerOrUsernameAndCappedAt50() {
        OwnerNotificationService service =
                new OwnerNotificationService(notificationRepository, auditLogRepository);
        AuditLog entry = new AuditLog();
        entry.setId(UUID.randomUUID());
        entry.setOwnerId(aliceId);
        entry.setPrincipal("alice");
        entry.setAction("PUBLISH");
        entry.setEntityName("Portfolio");
        entry.setCreatedAt(Instant.now());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        when(auditLogRepository.findByOwnerIdOrPrincipalOrderByCreatedAtDesc(
                eq(aliceId), eq("alice"), pageable.capture()))
                .thenReturn(List.of(entry));

        var logs = service.auditLogs(aliceId, "alice");
        assertEquals(1, logs.size());
        assertEquals("PUBLISH", logs.get(0).action());
        assertEquals(50, pageable.getValue().getPageSize());
    }

    // ------------------------------------------------------------ site sections/settings

    @Test
    void homepageSectionsSeedDefaultsWithSuffixedStoredKeys() {
        MeSiteService service = new MeSiteService(sectionRepository, settingRepository);
        List<HomepageSection> stored = new ArrayList<>();
        when(sectionRepository.findByOwnerIdOrderByDisplayOrderAscCreatedAtAsc(aliceId))
                .thenAnswer(inv -> new ArrayList<>(stored));
        when(sectionRepository.save(any(HomepageSection.class))).thenAnswer(inv -> {
            HomepageSection s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            if (!stored.contains(s)) stored.add(s);
            return s;
        });

        var sections = service.listSections(aliceId);
        assertEquals(10, sections.size());
        assertEquals("HERO", sections.get(0).sectionKey());
        assertTrue(sections.stream().noneMatch(s -> s.sectionKey().contains("#")),
                "API exposes canonical keys only");
        assertTrue(stored.stream().allMatch(
                s -> s.getSectionKey().endsWith("#" + aliceId) && aliceId.equals(s.getOwnerId())),
                "stored keys are owner-suffixed so pre-V18 global unique cannot collide");

        var updated = service.updateSections(aliceId, List.of(
                new HomepageSectionUpdate(null, "PROJECTS", "My Work", null, 1, false)));
        var projects = updated.stream()
                .filter(s -> s.sectionKey().equals("PROJECTS")).findFirst().orElseThrow();
        assertEquals("My Work", projects.title());
        assertFalse(projects.visible());
        assertEquals(1, projects.displayOrder());
    }

    @Test
    void siteSettingsAllowlistAliasesAndOwnerSuffix() {
        MeSiteService service = new MeSiteService(sectionRepository, settingRepository);
        when(settingRepository.findByOwnerId(aliceId)).thenReturn(List.of());
        assertEquals("dark", service.getSettings(aliceId).get("theme"));
        assertEquals("#38bdf8", service.getSettings(aliceId).get("accent"));

        assertThrows(BadRequestException.class, () -> service.updateSettings(
                aliceId, Map.of("MAINTENANCE_MODE", "true")));
        assertThrows(BadRequestException.class, () -> service.updateSettings(
                aliceId, Map.of("theme", "neon")));
        assertThrows(BadRequestException.class, () -> service.updateSettings(
                aliceId, Map.of("accent", "blue")));

        when(settingRepository.findByOwnerIdAndSettingKey(eq(aliceId), anyString()))
                .thenReturn(Optional.empty());
        ArgumentCaptor<SiteSetting> captor = ArgumentCaptor.forClass(SiteSetting.class);
        when(settingRepository.save(captor.capture())).thenAnswer(inv -> inv.getArgument(0));
        service.updateSettings(aliceId, Map.of("SITE_TITLE", "Alice Dev", "theme", "light"));
        assertTrue(captor.getAllValues().stream().allMatch(
                s -> s.getSettingKey().endsWith("#" + aliceId)
                        && aliceId.equals(s.getOwnerId())));
        assertTrue(captor.getAllValues().stream()
                .anyMatch(s -> s.getSettingKey().startsWith("siteTitle#")));
    }

    @Test
    void resumeHeaderSettingsAcceptedWithLongerSummary() {
        MeSiteService service = new MeSiteService(sectionRepository, settingRepository);
        when(settingRepository.findByOwnerId(aliceId)).thenReturn(List.of());
        assertEquals("", service.getSettings(aliceId).get("resumeFullName"));

        when(settingRepository.findByOwnerIdAndSettingKey(eq(aliceId), anyString()))
                .thenReturn(Optional.empty());
        when(settingRepository.save(any(SiteSetting.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        // Summary may exceed the generic 500-char setting limit (max 2000).
        service.updateSettings(aliceId, Map.of(
                "resumeFullName", "Alice A",
                "resumeHeadline", "Backend Developer",
                "resumeSummary", "x".repeat(1500)));
        assertThrows(BadRequestException.class, () -> service.updateSettings(
                aliceId, Map.of("resumeSummary", "x".repeat(2001))));
        assertThrows(BadRequestException.class, () -> service.updateSettings(
                aliceId, Map.of("resumeFullName", "x".repeat(501))));
    }

    // ------------------------------------------------------------ avatar

    private MeService meServiceWithProfile() {
        Profile profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(aliceId);
        profile.setFullName("Alice");
        profile.setHeadline("Dev");
        profile.setBio("");
        when(profileRepository.findByOwnerId(aliceId)).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.findById(aliceId)).thenReturn(Optional.of(alice));
        return new MeService(userRepository, profileRepository, projectRepository);
    }

    private static byte[] jpegBytes() {
        return new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 1, 2, 3};
    }

    private static byte[] pngBytes() {
        return new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 1};
    }

    @Test
    void avatarUploadStoresDataUrlAndDeleteClears() {
        MeService service = meServiceWithProfile();
        MeProfileDto dto = service.uploadAvatar(aliceId, jpegBytes(), "image/jpeg");
        assertTrue(dto.getAvatarUrl().startsWith("data:image/jpeg;base64,"));
        assertNull(service.deleteAvatar(aliceId).getAvatarUrl());
    }

    @Test
    void avatarValidationRejectsMismatchMagicAndOversize() {
        MeService service = meServiceWithProfile();
        // PNG bytes declared as jpeg.
        assertThrows(BadRequestException.class,
                () -> service.uploadAvatar(aliceId, pngBytes(), "image/jpeg"));
        // GIF magic is not allowed at all.
        assertThrows(BadRequestException.class, () -> service.uploadAvatar(
                aliceId, new byte[]{'G', 'I', 'F', '8', '9', 'a'}, "image/gif"));
        // Empty and oversize.
        assertThrows(BadRequestException.class,
                () -> service.uploadAvatar(aliceId, new byte[0], "image/png"));
        byte[] big = new byte[MeService.MAX_AVATAR_BYTES + 1];
        System.arraycopy(pngBytes(), 0, big, 0, pngBytes().length);
        assertThrows(BadRequestException.class,
                () -> service.uploadAvatar(aliceId, big, "image/png"));
        verify(profileRepository, never()).save(any());
    }

    @Test
    void profileAvatarUrlRules() {
        MeService service = meServiceWithProfile();
        MeProfileDto dto = new MeProfileDto();
        dto.setAvatarUrl("https://example.com/" + "a".repeat(600));
        BadRequestException e = assertThrows(BadRequestException.class,
                () -> service.updateProfile(aliceId, dto));
        assertTrue(e.getMessage().contains("/api/v1/me/profile/avatar"));

        dto.setAvatarUrl("data:image/png;base64,iVBORw0KGgo=");
        assertEquals("data:image/png;base64,iVBORw0KGgo=",
                service.updateProfile(aliceId, dto).getAvatarUrl());
    }

    // ------------------------------------------------------------ AI agent

    private MeAiAgentService aiService() {
        when(aiProvider.model()).thenReturn("gemini-2.5-flash");
        return new MeAiAgentService(aiConfigRepository, aiQueryLogRepository,
                userAiKeyRepository, encryptionService, portfolioService,
                aiProvider, new ObjectMapper());
    }

    private PortfolioService.PublishedSnapshot aliceSnapshot() {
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
        return new PortfolioService.PublishedSnapshot(aliceId, "alice", payload);
    }

    @Test
    void aiChatUnavailableWhenDisabledOrNoKey() {
        MeAiAgentService service = aiService();
        when(portfolioService.publishedSnapshot("alice")).thenReturn(aliceSnapshot());
        when(userAiKeyRepository.findByUserId(aliceId)).thenReturn(Optional.empty());

        // No stored config (enabled by default) and no platform/BYOK key.
        when(aiConfigRepository.findByOwnerId(aliceId)).thenReturn(Optional.empty());
        when(aiProvider.platformConfigured()).thenReturn(false);
        var noKey = service.chat("alice", "What has Alice built?", "1.2.3.4");
        assertFalse(noKey.available());
        assertEquals("Ask AI is not available for this portfolio yet.", noKey.answer());

        // Owner disabled the agent: unavailable even with a platform key.
        AiConfiguration disabled = new AiConfiguration();
        disabled.setOwnerId(aliceId);
        disabled.setEnabled(false);
        disabled.setSystemPrompt("custom");
        when(aiConfigRepository.findByOwnerId(aliceId)).thenReturn(Optional.of(disabled));
        when(aiProvider.platformConfigured()).thenReturn(true);
        var disabledResult = service.chat("alice", "What has Alice built?", "1.2.3.4");
        assertFalse(disabledResult.available());
        assertEquals("Ask AI is not available for this portfolio yet.",
                disabledResult.answer());
        verify(aiProvider, never()).complete(any(), any(), any(), any(), any(), any());
    }

    @Test
    void aiChatAnswersFromOwnPublishedSnapshotOnly() {
        MeAiAgentService service = aiService();
        when(portfolioService.publishedSnapshot("alice")).thenReturn(aliceSnapshot());
        when(aiConfigRepository.findByOwnerId(aliceId)).thenReturn(Optional.empty());
        when(userAiKeyRepository.findByUserId(aliceId)).thenReturn(Optional.empty());
        when(aiProvider.platformConfigured()).thenReturn(true);
        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        when(aiProvider.complete(isNull(), anyString(), userPrompt.capture(),
                any(), any(), any()))
                .thenReturn(new AiProvider.AiCompletion(
                        "{\"answer\":\"Alice built AlphaAPI.\"}", 42));

        var result = service.chat("alice", "What has Alice built?", "1.2.3.4");
        assertTrue(result.available());
        assertEquals("Alice built AlphaAPI.", result.answer());
        assertTrue(userPrompt.getValue().contains("AlphaAPI"));
        assertTrue(userPrompt.getValue().contains("Alice A"));
        assertFalse(userPrompt.getValue().contains("bob"));
        // Query logged with the portfolio owner id.
        ArgumentCaptor<com.raviranjan.os.domain.entity.AiQueryLog> logCaptor =
                ArgumentCaptor.forClass(com.raviranjan.os.domain.entity.AiQueryLog.class);
        verify(aiQueryLogRepository).save(logCaptor.capture());
        assertEquals(aliceId, logCaptor.getValue().getOwnerId());
    }

    @Test
    void aiChatUnpublishedIs404() {
        MeAiAgentService service = aiService();
        when(portfolioService.publishedSnapshot("ghost"))
                .thenThrow(new ResourceNotFoundException("Portfolio not found"));
        assertThrows(ResourceNotFoundException.class,
                () -> service.chat("ghost", "hi", "1.2.3.4"));
    }

    @Test
    void aiConfigDefaultsAndValidation() {
        MeAiAgentService service = aiService();
        when(aiConfigRepository.findByOwnerId(aliceId)).thenReturn(Optional.empty());
        AiConfigDto defaults = service.getConfig(aliceId);
        assertTrue(defaults.enabled());
        assertFalse(defaults.systemPrompt().toLowerCase().contains("raviranjan"));
        assertThrows(BadRequestException.class, () -> service.updateConfig(aliceId,
                new AiConfigDto(true, "p", "gemini-2.5-flash", 3.0, 1024)));
        assertThrows(BadRequestException.class, () -> service.updateConfig(aliceId,
                new AiConfigDto(true, "p", "bad model!", 0.3, 1024)));
    }

    // ------------------------------------------------------------ account

    private UserAccountService accountService() {
        return new UserAccountService(userRepository, adminUserRepository, roleRepository,
                resetTokenRepository, verificationTokenRepository, passwordEncoder,
                mailService, sessionService, 1, 24);
    }

    @Test
    void usernameChangeValidationAndSuccess() {
        UserAccountService service = accountService();
        when(userRepository.findById(aliceId)).thenReturn(Optional.of(alice));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThrows(BadRequestException.class,
                () -> service.changeUsername(aliceId, "alice"));       // same
        assertThrows(BadRequestException.class,
                () -> service.changeUsername(aliceId, "admin"));       // reserved
        assertThrows(BadRequestException.class,
                () -> service.changeUsername(aliceId, "Al ice!"));     // pattern
        when(userRepository.existsByUsernameIgnoreCase("bob")).thenReturn(true);
        assertThrows(BadRequestException.class,
                () -> service.changeUsername(aliceId, "bob"));         // taken

        when(userRepository.existsByUsernameIgnoreCase("alice_dev")).thenReturn(false);
        when(adminUserRepository.existsByUsername("alice_dev")).thenReturn(false);
        String previous = service.changeUsername(aliceId, "Alice_Dev");
        assertEquals("alice", previous);
        assertEquals("alice_dev", alice.getUsername());
    }

    @Test
    void resendVerificationHonestAboutAlreadyVerified() {
        UserAccountService service = accountService();
        when(userRepository.findById(aliceId)).thenReturn(Optional.of(alice));

        alice.setEmailVerifiedAt(Instant.now());
        assertFalse(service.resendVerification(aliceId));
        verify(mailService, never()).sendEmailVerification(any(), any());

        alice.setEmailVerifiedAt(null);
        EmailVerificationToken old = new EmailVerificationToken();
        old.setUserId(aliceId);
        when(verificationTokenRepository.findByUserId(aliceId)).thenReturn(List.of(old));
        assertTrue(service.resendVerification(aliceId));
        assertNotNull(old.getRevokedAt(), "outstanding tokens are revoked");
        verify(mailService).sendEmailVerification(eq("alice@example.com"), anyString());
    }

    // ------------------------------------------------------------ project sub-resources

    @Test
    void projectSubresourcesAreOwnerChecked() {
        MeProjectSubresourcesService service = new MeProjectSubresourcesService(
                projectRepository, milestoneRepository, taskRepository,
                decisionRepository, changelogRepository);
        UUID projectId = UUID.randomUUID();
        Project project = new Project();
        project.setId(projectId);
        project.setOwnerId(aliceId);
        when(projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(projectId, aliceId))
                .thenReturn(Optional.of(project));
        when(projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(projectId, bobId))
                .thenReturn(Optional.empty());

        MilestoneDto milestone = new MilestoneDto();
        milestone.setTitle("v1 launch");
        assertThrows(ResourceNotFoundException.class,
                () -> service.listMilestones(bobId, projectId));
        assertThrows(ResourceNotFoundException.class,
                () -> service.createMilestone(bobId, projectId, milestone));
        assertThrows(ResourceNotFoundException.class,
                () -> service.deleteTask(bobId, projectId, UUID.randomUUID()));

        when(milestoneRepository.save(any())).thenAnswer(inv -> {
            var m = (com.raviranjan.os.domain.entity.ProjectMilestone) inv.getArgument(0);
            m.setId(UUID.randomUUID());
            return m;
        });
        assertEquals("v1 launch",
                service.createMilestone(aliceId, projectId, milestone).getTitle());

        // Task pointing at a milestone from another project is rejected.
        TaskDto task = new TaskDto();
        task.setTitle("Ship it");
        task.setMilestoneId(UUID.randomUUID());
        when(milestoneRepository.findByIdAndProjectId(task.getMilestoneId(), projectId))
                .thenReturn(Optional.empty());
        assertThrows(BadRequestException.class,
                () -> service.createTask(aliceId, projectId, task));
    }

    // ------------------------------------------------------------ integration sync

    @Test
    void integrationSyncIsHonest501ReasonAndOwnerChecked() {
        MeModulesService service = new MeModulesService(articleRepository, labRepository,
                researchRepository, dsaProblemRepository, dsaNoteRepository,
                storyRepository, integrationRepository);
        IntegrationAccount account = new IntegrationAccount();
        account.setOwnerId(aliceId);
        account.setProvider(ProviderType.GITHUB);
        account.setAccountIdentifier("alice-dev");
        account.setEnabled(true);
        when(integrationRepository.findByOwnerIdAndProvider(aliceId, ProviderType.GITHUB))
                .thenReturn(Optional.of(account));
        when(integrationRepository.findByOwnerIdAndProvider(bobId, ProviderType.GITHUB))
                .thenReturn(Optional.empty());

        String reason = service.integrationSyncUnavailableReason(aliceId, "github");
        assertTrue(reason.contains("not available yet"));
        assertThrows(ResourceNotFoundException.class,
                () -> service.integrationSyncUnavailableReason(bobId, "github"));
        assertThrows(BadRequestException.class,
                () -> service.integrationSyncUnavailableReason(aliceId, "whatsapp"));
    }
}
