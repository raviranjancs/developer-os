package com.raviranjan.os.template;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.config.TemplateSeeder;
import com.raviranjan.os.controller.SuperAdminTemplateController;
import com.raviranjan.os.domain.entity.AdminUser;
import com.raviranjan.os.domain.entity.AuditLog;
import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.PortfolioPublication;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.entity.TemplateVersion;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.entity.UserTemplatePreference;
import com.raviranjan.os.domain.enums.TemplatePricingType;
import com.raviranjan.os.domain.enums.TemplateStatus;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.dto.template.TemplateDtos.AdminTemplateRequest;
import com.raviranjan.os.dto.template.TemplateDtos.PublishTemplateRequest;
import com.raviranjan.os.dto.template.TemplateDtos.SelectTemplateRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.EntitlementRequiredException;
import com.raviranjan.os.exception.GlobalExceptionHandler;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AchievementRepository;
import com.raviranjan.os.repository.AnalyticsEventRepository;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.AuditLogRepository;
import com.raviranjan.os.repository.CertificationRepository;
import com.raviranjan.os.repository.ContactInquiryRepository;
import com.raviranjan.os.repository.ContributionStoryRepository;
import com.raviranjan.os.repository.DsaNoteRepository;
import com.raviranjan.os.repository.DsaProblemRepository;
import com.raviranjan.os.repository.EducationRepository;
import com.raviranjan.os.repository.ExperienceRepository;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.repository.LabExperimentRepository;
import com.raviranjan.os.repository.PortfolioPublicationRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.ResearchRepository;
import com.raviranjan.os.repository.SkillRepository;
import com.raviranjan.os.repository.SocialLinkRepository;
import com.raviranjan.os.repository.TemplateRepository;
import com.raviranjan.os.repository.TemplateVersionRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.repository.UserTemplatePreferenceRepository;
import com.raviranjan.os.security.UserPrincipal;
import com.raviranjan.os.service.DefaultTemplateEntitlementService;
import com.raviranjan.os.service.PortfolioService;
import com.raviranjan.os.service.PortfolioSnapshotBuilder;
import com.raviranjan.os.service.TemplateService;
import com.raviranjan.os.service.security.ContactModerationService;
import com.raviranjan.os.service.security.ContactRateLimiter;
import com.raviranjan.os.service.security.ContactValidator;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Phase 5 template registry: public catalogue visibility, owner selection
 * + theme allowlists, premium entitlement gate (selection and publish),
 * premium preview without side effects, content preservation across
 * switches, super-admin CRUD/versioning/audit, seeder idempotency and
 * pre-Phase-5 snapshot compatibility. Service-level Mockito style with
 * stateful fake repositories, like PortfolioServiceTest.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TemplateServiceTest {

    @Mock UserRepository userRepository;
    @Mock ProfileRepository profileRepository;
    @Mock PortfolioRepository portfolioRepository;
    @Mock PortfolioPublicationRepository publicationRepository;
    @Mock ContactInquiryRepository contactInquiryRepository;
    @Mock AnalyticsEventRepository analyticsEventRepository;
    @Mock ProjectRepository projectRepository;
    @Mock ExperienceRepository experienceRepository;
    @Mock EducationRepository educationRepository;
    @Mock SkillRepository skillRepository;
    @Mock AchievementRepository achievementRepository;
    @Mock CertificationRepository certificationRepository;
    @Mock SocialLinkRepository socialLinkRepository;
    @Mock ArticleRepository articleRepository;
    @Mock LabExperimentRepository labRepository;
    @Mock ResearchRepository researchRepository;
    @Mock DsaProblemRepository dsaProblemRepository;
    @Mock DsaNoteRepository dsaNoteRepository;
    @Mock ContributionStoryRepository storyRepository;
    @Mock IntegrationAccountRepository integrationRepository;
    @Mock ContactModerationService moderationService;
    @Mock TemplateRepository templateRepository;
    @Mock TemplateVersionRepository templateVersionRepository;
    @Mock UserTemplatePreferenceRepository preferenceRepository;
    @Mock AuditLogRepository auditLogRepository;

    final Map<UUID, User> users = new HashMap<>();
    final Map<UUID, Profile> profiles = new HashMap<>();
    final Map<UUID, Portfolio> portfolios = new HashMap<>();
    final Map<UUID, List<Project>> projects = new HashMap<>();
    final Map<String, Template> templates = new HashMap<>();
    final Map<UUID, UserTemplatePreference> preferences = new HashMap<>();
    final List<TemplateVersion> versions = new ArrayList<>();
    final List<PortfolioPublication> publications = new ArrayList<>();
    final List<AuditLog> auditLogs = new ArrayList<>();

    TemplateService templateService;
    PortfolioService portfolioService;
    SuperAdminTemplateController superAdminController;
    User alice;

    @BeforeEach
    void setUp() {
        alice = new User();
        alice.setId(UUID.randomUUID());
        alice.setUsername("alice");
        alice.setEmail("alice@example.com");
        alice.setPasswordHash("hash");
        alice.setStatus(UserStatus.ACTIVE);
        users.put(alice.getId(), alice);

        Profile profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(alice.getId());
        profile.setFullName("Alice A");
        profile.setHeadline("Backend Engineer");
        profiles.put(alice.getId(), profile);

        // The five seeded templates (same shape as TemplateSeeder/V12).
        addTemplate("showcase-default", "Showcase Default", "Signature",
                TemplatePricingType.FREE, null, TemplateStatus.PUBLISHED, 1);
        addTemplate("minimal-developer", "Minimal Developer", "Minimal",
                TemplatePricingType.FREE, null, TemplateStatus.PUBLISHED, 2);
        addTemplate("modern-professional", "Modern Professional", "Professional",
                TemplatePricingType.FREE, null, TemplateStatus.PUBLISHED, 3);
        addTemplate("editorial", "Editorial", "Editorial",
                TemplatePricingType.ONE_TIME, new BigDecimal("499.00"), TemplateStatus.PUBLISHED, 4);
        addTemplate("technical-engineer", "Technical Engineer", "Technical",
                TemplatePricingType.SUBSCRIPTION, new BigDecimal("199.00"), TemplateStatus.PUBLISHED, 5);

        when(userRepository.findById(any())).thenAnswer(inv ->
                Optional.ofNullable(users.get(inv.getArgument(0))));
        when(userRepository.findByUsernameIgnoreCase(anyString())).thenAnswer(inv ->
                users.values().stream()
                        .filter(u -> u.getUsername().equalsIgnoreCase(inv.getArgument(0)))
                        .findFirst());
        when(profileRepository.findByOwnerId(any())).thenAnswer(inv ->
                Optional.ofNullable(profiles.get(inv.getArgument(0))));
        when(portfolioRepository.findFirstByOwnerIdOrderByIsDefaultDescCreatedAtAsc(any())).thenAnswer(inv ->
                Optional.ofNullable(portfolios.get(inv.getArgument(0))));
        when(portfolioRepository.save(any(Portfolio.class))).thenAnswer(inv -> {
            Portfolio p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            p.setUpdatedAt(Instant.now());
            portfolios.put(p.getOwnerId(), p);
            return p;
        });
        when(publicationRepository.save(any(PortfolioPublication.class))).thenAnswer(inv -> {
            PortfolioPublication pub = inv.getArgument(0);
            if (pub.getId() == null) pub.setId(UUID.randomUUID());
            publications.add(pub);
            return pub;
        });
        when(publicationRepository.findFirstByPortfolioIdOrderByPublishedAtDesc(any()))
                .thenAnswer(inv -> publications.stream()
                        .filter(pub -> pub.getPortfolioId().equals(inv.getArgument(0)))
                        .reduce((first, second) -> second));
        when(projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(any()))
                .thenAnswer(inv -> projects.getOrDefault(inv.getArgument(0), List.of()));
        when(analyticsEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        when(templateRepository.findByKey(anyString())).thenAnswer(inv ->
                Optional.ofNullable(templates.get(inv.getArgument(0))));
        when(templateRepository.existsByKey(anyString())).thenAnswer(inv ->
                templates.containsKey(inv.getArgument(0)));
        when(templateRepository.findByStatusOrderBySortOrderAscNameAsc(any())).thenAnswer(inv ->
                templates.values().stream()
                        .filter(t -> t.getStatus() == inv.getArgument(0))
                        .sorted(Comparator.comparingInt(Template::getSortOrder)
                                .thenComparing(Template::getName))
                        .toList());
        when(templateRepository.findAllByOrderBySortOrderAscNameAsc()).thenAnswer(inv ->
                templates.values().stream()
                        .sorted(Comparator.comparingInt(Template::getSortOrder)
                                .thenComparing(Template::getName))
                        .toList());
        when(templateRepository.save(any(Template.class))).thenAnswer(inv -> {
            Template t = inv.getArgument(0);
            if (t.getId() == null) t.setId(UUID.randomUUID());
            t.setUpdatedAt(Instant.now());
            templates.put(t.getKey(), t);
            return t;
        });
        when(templateVersionRepository.save(any(TemplateVersion.class))).thenAnswer(inv -> {
            TemplateVersion v = inv.getArgument(0);
            if (v.getId() == null) v.setId(UUID.randomUUID());
            versions.add(v);
            return v;
        });
        when(templateVersionRepository.existsByTemplateIdAndVersion(any(), anyInt()))
                .thenAnswer(inv -> versions.stream().anyMatch(v ->
                        v.getTemplateId().equals(inv.getArgument(0))
                                && v.getVersion() == (int) inv.getArgument(1)));
        when(preferenceRepository.findByUserId(any())).thenAnswer(inv ->
                Optional.ofNullable(preferences.get(inv.getArgument(0))));
        when(preferenceRepository.save(any(UserTemplatePreference.class))).thenAnswer(inv -> {
            UserTemplatePreference p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            preferences.put(p.getUserId(), p);
            return p;
        });
        when(auditLogRepository.save(any(AuditLog.class))).thenAnswer(inv -> {
            AuditLog log = inv.getArgument(0);
            if (log.getId() == null) log.setId(UUID.randomUUID());
            auditLogs.add(log);
            return log;
        });

        templateService = new TemplateService(templateRepository, templateVersionRepository,
                preferenceRepository, portfolioRepository, auditLogRepository,
                new DefaultTemplateEntitlementService(
                                org.mockito.Mockito.mock(com.raviranjan.os.repository.EntitlementRepository.class),
                                org.mockito.Mockito.mock(com.raviranjan.os.repository.SubscriptionRepository.class)));
        PortfolioSnapshotBuilder builder = new PortfolioSnapshotBuilder(
                projectRepository, experienceRepository, educationRepository, skillRepository,
                achievementRepository, certificationRepository, socialLinkRepository,
                articleRepository, labRepository, researchRepository, dsaProblemRepository,
                dsaNoteRepository, storyRepository, integrationRepository);
        portfolioService = new PortfolioService(
                userRepository, profileRepository, portfolioRepository, publicationRepository,
                contactInquiryRepository, analyticsEventRepository, builder,
                new ContactValidator(), new ContactRateLimiter(null, 100, 600),
                moderationService, templateService, new ObjectMapper());
        superAdminController = new SuperAdminTemplateController(templateService);
    }

    // ---------------------------------------------------------------
    // Public catalogue
    // ---------------------------------------------------------------

    @Test
    void publicListHidesDraftAndArchivedAndIsSorted() {
        addTemplate("secret-draft", "Secret Draft", "Minimal",
                TemplatePricingType.FREE, null, TemplateStatus.DRAFT, 0);
        addTemplate("old-archived", "Old Archived", "Minimal",
                TemplatePricingType.FREE, null, TemplateStatus.ARCHIVED, 0);

        var list = templateService.listPublic();
        assertEquals(List.of("showcase-default", "minimal-developer", "modern-professional",
                "editorial", "technical-engineer"),
                list.stream().map(t -> t.key()).toList());
        assertTrue(list.get(0).entitled(), "FREE is entitled on the public list");
        assertFalse(list.get(3).entitled(), "premium is not entitled on the public list");
        assertFalse(list.get(4).entitled());
        assertTrue(list.stream().noneMatch(t -> t.selected()));
        assertEquals(new BigDecimal("499.00"), list.get(3).priceAmount());
        assertEquals("INR", list.get(3).currency());
        assertNull(list.get(0).priceAmount(), "FREE price is null");
    }

    @Test
    void publicGetDraftArchivedUnknownAre404() {
        addTemplate("secret-draft", "Secret Draft", "Minimal",
                TemplatePricingType.FREE, null, TemplateStatus.DRAFT, 6);
        addTemplate("old-archived", "Old Archived", "Minimal",
                TemplatePricingType.FREE, null, TemplateStatus.ARCHIVED, 7);
        assertThrows(ResourceNotFoundException.class, () -> templateService.getPublic("secret-draft"));
        assertThrows(ResourceNotFoundException.class, () -> templateService.getPublic("old-archived"));
        assertThrows(ResourceNotFoundException.class, () -> templateService.getPublic("nope"));
        var editorial = templateService.getPublic("editorial");
        assertEquals("ONE_TIME", editorial.pricingType());
        assertFalse(editorial.entitled());
    }

    // ---------------------------------------------------------------
    // Owner selection + theme
    // ---------------------------------------------------------------

    @Test
    void meTemplateAutoDefaultsWithoutPortfolioRow() {
        var me = templateService.getMeTemplate(alice.getId());
        assertEquals("showcase-default", me.template().key());
        assertTrue(me.template().selected());
        assertTrue(me.template().entitled());
        assertEquals(Map.of("accent", "ink", "mode", "auto"), me.themeOptions());
        assertTrue(portfolios.isEmpty(), "GET must not create rows");
    }

    @Test
    void freeSelectionPersistsAndPublishSnapshotCarriesTemplateAndTheme() {
        var selected = templateService.selectTemplate(alice.getId(),
                new SelectTemplateRequest("modern-professional",
                        Map.of("accent", "teal", "mode", "dark")));
        assertEquals("modern-professional", selected.template().key());
        assertTrue(selected.template().selected());
        assertEquals(Map.of("accent", "teal", "mode", "dark"), selected.themeOptions());

        assertEquals("modern-professional", preferences.get(alice.getId()).getTemplateKey());
        assertEquals("modern-professional", portfolios.get(alice.getId()).getTemplateKey(),
                "preference and portfolio row stay in sync");
        assertEquals("modern-professional",
                templateService.getMeTemplate(alice.getId()).template().key());

        portfolioService.publish(alice.getId());
        String payload = publications.get(publications.size() - 1).getPayload();
        assertTrue(payload.contains("\"templateKey\":\"modern-professional\""), payload);
        assertTrue(payload.contains("\"themeOptions\""), payload);
        assertTrue(payload.contains("\"accent\":\"teal\""), payload);
        assertTrue(payload.contains("\"mode\":\"dark\""), payload);

        PublicPortfolioDto publicDto = portfolioService.getPublic("alice", "203.0.113.1", null);
        assertEquals("modern-professional", publicDto.templateKey());
        assertEquals(Map.of("accent", "teal", "mode", "dark"), publicDto.themeOptions());
    }

    @Test
    void premiumSelectionIs403WithCodeAndChangesNothing() {
        EntitlementRequiredException ex = assertThrows(EntitlementRequiredException.class,
                () -> templateService.selectTemplate(alice.getId(),
                        new SelectTemplateRequest("editorial", null)));
        assertEquals("TEMPLATE_ENTITLEMENT_REQUIRED", ex.getCode());

        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/v1/me/template");
        var response = new GlobalExceptionHandler().handleEntitlementRequired(ex, request);
        assertEquals(403, response.getStatusCode().value());
        assertEquals("TEMPLATE_ENTITLEMENT_REQUIRED", response.getBody().getCode());
        assertEquals(403, response.getBody().getStatus());

        assertTrue(preferences.isEmpty());
        assertTrue(portfolios.isEmpty());
        assertEquals("showcase-default",
                templateService.getMeTemplate(alice.getId()).template().key());
    }

    @Test
    void selectionUnknownDraftArchivedAre404() {
        addTemplate("secret-draft", "Secret Draft", "Minimal",
                TemplatePricingType.FREE, null, TemplateStatus.DRAFT, 6);
        assertThrows(ResourceNotFoundException.class, () -> templateService.selectTemplate(
                alice.getId(), new SelectTemplateRequest("nope", null)));
        assertThrows(ResourceNotFoundException.class, () -> templateService.selectTemplate(
                alice.getId(), new SelectTemplateRequest("secret-draft", null)));
        assertThrows(BadRequestException.class, () -> templateService.selectTemplate(
                alice.getId(), new SelectTemplateRequest("  ", null)));
    }

    @Test
    void invalidAccentOrModeIs400AndMissingThemeKeepsCurrent() {
        assertThrows(BadRequestException.class, () -> templateService.selectTemplate(
                alice.getId(), new SelectTemplateRequest("minimal-developer",
                        Map.of("accent", "purple"))));
        assertThrows(BadRequestException.class, () -> templateService.selectTemplate(
                alice.getId(), new SelectTemplateRequest("minimal-developer",
                        Map.of("mode", "sepia"))));
        assertTrue(preferences.isEmpty(), "invalid theme must not persist");

        templateService.selectTemplate(alice.getId(), new SelectTemplateRequest(
                "minimal-developer", Map.of("accent", "amber", "mode", "light")));
        // Missing themeOptions keeps current theme; partial keeps the rest.
        var switched = templateService.selectTemplate(alice.getId(),
                new SelectTemplateRequest("modern-professional", null));
        assertEquals(Map.of("accent", "amber", "mode", "light"), switched.themeOptions());
        var partial = templateService.selectTemplate(alice.getId(),
                new SelectTemplateRequest("modern-professional", Map.of("mode", "dark")));
        assertEquals(Map.of("accent", "amber", "mode", "dark"), partial.themeOptions());
    }

    // ---------------------------------------------------------------
    // Preview + switching
    // ---------------------------------------------------------------

    @Test
    void previewPremiumAllowedForNonEntitledAndChangesNothing() {
        portfolioService.publish(alice.getId());
        int publicationCount = publications.size();

        PublicPortfolioDto preview = portfolioService.preview(alice.getId(), "editorial");
        assertEquals("editorial", preview.templateKey());
        assertNull(preview.publishedAt());
        assertEquals(Map.of("accent", "ink", "mode", "auto"), preview.themeOptions());

        assertEquals("showcase-default",
                templateService.getMeTemplate(alice.getId()).template().key(),
                "preview must not change selection");
        assertEquals("showcase-default", portfolios.get(alice.getId()).getTemplateKey());
        assertEquals(publicationCount, publications.size(),
                "preview must not touch the published snapshot");
        assertEquals("showcase-default",
                portfolioService.getPublic("alice", "203.0.113.2", null).templateKey());

        assertThrows(ResourceNotFoundException.class,
                () -> portfolioService.preview(alice.getId(), "nope"));
        addTemplate("secret-draft", "Secret Draft", "Minimal",
                TemplatePricingType.FREE, null, TemplateStatus.DRAFT, 6);
        assertThrows(ResourceNotFoundException.class,
                () -> portfolioService.preview(alice.getId(), "secret-draft"));
    }

    @Test
    void templateSwitchPreservesContent() {
        projects.put(alice.getId(), new ArrayList<>(List.of(
                project("Alpha", "alpha"), project("Beta", "beta"))));

        var before = portfolioService.preview(alice.getId());
        templateService.selectTemplate(alice.getId(),
                new SelectTemplateRequest("minimal-developer", Map.of("accent", "forest")));
        var after = portfolioService.preview(alice.getId());
        var premiumPreview = portfolioService.preview(alice.getId(), "technical-engineer");

        assertEquals("showcase-default", before.templateKey());
        assertEquals("minimal-developer", after.templateKey());
        assertEquals(List.of("Alpha", "Beta"),
                before.projects().stream().map(p -> p.title()).toList());
        assertEquals(before.projects(), after.projects(),
                "switching templates must not duplicate or destroy content");
        assertEquals(before.projects(), premiumPreview.projects());
        assertEquals(before.profile(), after.profile());
    }

    // ---------------------------------------------------------------
    // Publish-time gate / fallback
    // ---------------------------------------------------------------

    @Test
    void publishPremiumWithoutEntitlementIs403() {
        // Force a premium selection (as if entitlement was revoked).
        UserTemplatePreference preference = new UserTemplatePreference();
        preference.setUserId(alice.getId());
        preference.setTemplateKey("editorial");
        preferences.put(alice.getId(), preference);

        assertThrows(EntitlementRequiredException.class,
                () -> portfolioService.publish(alice.getId()));
        assertTrue(publications.isEmpty());
    }

    @Test
    void publishFallsBackWhenSelectedTemplateArchived() {
        templateService.selectTemplate(alice.getId(),
                new SelectTemplateRequest("minimal-developer", null));
        templateService.archiveForAdmin("root", "minimal-developer");

        var status = portfolioService.publish(alice.getId());
        assertEquals("PUBLISHED", status.status());
        assertEquals("showcase-default", status.templateKey(),
                "archived selection falls back instead of breaking publish");
        assertEquals("minimal-developer", preferences.get(alice.getId()).getTemplateKey(),
                "preference is retained for when the template returns");
        assertEquals("showcase-default",
                portfolioService.getPublic("alice", "203.0.113.3", null).templateKey());
    }

    // ---------------------------------------------------------------
    // Super-admin
    // ---------------------------------------------------------------

    @Test
    void superAdminCrudPublishUnpublishArchiveFlowWithAudit() {
        Authentication admin = adminAuth();
        var created = superAdminController.create(new AdminTemplateRequest(
                "creative-studio", "Creative Studio", "Creative", "Bold creative layout.",
                null, TemplatePricingType.ONE_TIME, new BigDecimal("799"), "inr",
                "Showcase sections v1", 6), admin);
        assertEquals(201, created.getStatusCode().value());
        assertEquals("DRAFT", created.getBody().getData().status());
        assertNull(created.getBody().getData().entitled(),
                "premium reports null entitled in admin context");
        assertEquals("INR", created.getBody().getData().currency());
        assertTrue(templateService.listPublic().stream()
                .noneMatch(t -> t.key().equals("creative-studio")), "draft hidden in public");

        var updated = superAdminController.update("creative-studio", new AdminTemplateRequest(
                null, "Creative Studio Pro", null, null, null, null,
                new BigDecimal("899"), null, null, null), admin);
        assertEquals("Creative Studio Pro", updated.getBody().getData().name());
        assertEquals(new BigDecimal("899"), updated.getBody().getData().priceAmount());
        assertEquals("Creative", updated.getBody().getData().category(),
                "null fields keep current values on update");

        var published = superAdminController.publish("creative-studio",
                new PublishTemplateRequest("First release"), admin);
        assertEquals("PUBLISHED", published.getBody().getData().status());
        assertEquals(1, published.getBody().getData().version());
        assertEquals(1, versions.size());
        assertEquals("First release", versions.get(0).getChangelog());
        assertTrue(templateService.listPublic().stream()
                .anyMatch(t -> t.key().equals("creative-studio")));

        var unpublished = superAdminController.unpublish("creative-studio", admin);
        assertEquals("DRAFT", unpublished.getBody().getData().status());

        var republished = superAdminController.publish("creative-studio", null, admin);
        assertEquals(2, republished.getBody().getData().version(),
                "re-publish bumps the version");
        assertEquals(2, versions.size());

        var archived = superAdminController.archive("creative-studio", admin);
        assertEquals("ARCHIVED", archived.getBody().getData().status());
        assertThrows(ResourceNotFoundException.class,
                () -> templateService.getPublic("creative-studio"));
        // Super-admin list still sees every status.
        assertTrue(superAdminController.list(admin).getBody().getData().stream()
                .anyMatch(t -> t.key().equals("creative-studio")
                        && t.status().equals("ARCHIVED")));

        assertEquals(List.of("TEMPLATE_CREATE", "TEMPLATE_UPDATE", "TEMPLATE_PUBLISH",
                        "TEMPLATE_UNPUBLISH", "TEMPLATE_PUBLISH", "TEMPLATE_ARCHIVE"),
                auditLogs.stream().map(AuditLog::getAction).toList());
        assertTrue(auditLogs.stream().allMatch(l ->
                "root".equals(l.getPrincipal())
                        && "Template".equals(l.getEntityName())
                        && "creative-studio".equals(l.getEntityId())));
        assertNull(auditLogs.get(0).getOldState());
        assertTrue(auditLogs.get(1).getOldState().contains("priceAmount=799"));
        assertTrue(auditLogs.get(1).getNewState().contains("priceAmount=899"));
    }

    @Test
    void regularUserIs403OnSuperAdminEndpoints() {
        Authentication user = userAuth();
        // Defence in depth in the controller; the SecurityConfig matcher
        // (/api/v1/super-admin/** hasRole SUPER_ADMIN) also 403s USER and
        // 401s unauthenticated at the filter chain.
        assertThrows(AccessDeniedException.class, () -> superAdminController.list(user));
        assertThrows(AccessDeniedException.class, () -> superAdminController.create(
                new AdminTemplateRequest("x-template", "X", null, null, null,
                        TemplatePricingType.FREE, null, null, null, null), user));
        assertThrows(AccessDeniedException.class,
                () -> superAdminController.publish("editorial", null, user));
        assertThrows(AccessDeniedException.class,
                () -> superAdminController.archive("editorial", user));
        assertThrows(AccessDeniedException.class, () -> superAdminController.list(null));
        assertTrue(auditLogs.isEmpty());
    }

    @Test
    void superAdminValidation() {
        Authentication admin = adminAuth();
        // Bad key pattern / duplicate / blank name / premium without price /
        // negative price / bad currency / immutable key.
        assertThrows(BadRequestException.class, () -> superAdminController.create(
                adminRequest("Bad Key!", "Name", TemplatePricingType.FREE, null), admin));
        assertThrows(BadRequestException.class, () -> superAdminController.create(
                adminRequest("editorial", "Dupe", TemplatePricingType.FREE, null), admin));
        assertThrows(BadRequestException.class, () -> superAdminController.create(
                adminRequest("new-one", "  ", TemplatePricingType.FREE, null), admin));
        assertThrows(BadRequestException.class, () -> superAdminController.create(
                adminRequest("new-one", "Name", TemplatePricingType.ONE_TIME, null), admin));
        assertThrows(BadRequestException.class, () -> superAdminController.create(
                adminRequest("new-one", "Name", TemplatePricingType.ONE_TIME,
                        new BigDecimal("-1")), admin));
        assertThrows(BadRequestException.class, () -> superAdminController.create(
                new AdminTemplateRequest("new-one", "Name", null, null, null,
                        TemplatePricingType.FREE, null, "RUPEES", null, null), admin));
        assertThrows(BadRequestException.class, () -> superAdminController.update(
                "editorial", adminRequest("renamed", "Name", null, null), admin));
        assertThrows(ResourceNotFoundException.class, () -> superAdminController.update(
                "nope", adminRequest(null, "Name", null, null), admin));
        assertTrue(auditLogs.isEmpty(), "failed validation writes no audit rows");
    }

    // ---------------------------------------------------------------
    // Seeder + old snapshots
    // ---------------------------------------------------------------

    @Test
    void seederIsIdempotentAndNeverOverwritesAdminEdits() {
        templates.clear();
        versions.clear();
        TemplateSeeder seeder = new TemplateSeeder(templateRepository, templateVersionRepository);
        seeder.run();
        seeder.run();
        // 5 Phase 5 templates + oneaios-developer (Phase 9).
        assertEquals(6, templates.size());
        assertEquals(6, versions.size());
        assertTrue(templates.values().stream()
                .allMatch(t -> t.getStatus() == TemplateStatus.PUBLISHED));
        assertEquals(new BigDecimal("499.00"), templates.get("editorial").getPriceAmount());
        assertEquals(new BigDecimal("199.00"), templates.get("technical-engineer").getPriceAmount());
        assertNull(templates.get("showcase-default").getPreviewImageUrl());

        templates.get("editorial").setStatus(TemplateStatus.ARCHIVED);
        seeder.run();
        assertEquals(TemplateStatus.ARCHIVED, templates.get("editorial").getStatus(),
                "restart must not resurrect an archived template");
        assertEquals(6, templates.size());
    }

    @Test
    void oldSnapshotWithoutThemeOptionsStillDeserializesAndServes() throws Exception {
        String oldJson = """
                {"username":"alice","templateKey":"showcase-default",
                 "publishedAt":"2026-12-27T10:00:00Z",
                 "profile":{"fullName":"Alice A","headline":"Backend Engineer","bio":null,
                   "avatarUrl":null,"location":null,"email":null,
                   "availableForHire":false,"resumeUrl":null},
                 "projects":[],"experiences":[],"education":[],"skills":[],
                 "achievements":[],"certifications":[],"socialLinks":[]}
                """;
        PublicPortfolioDto parsed = new ObjectMapper().findAndRegisterModules()
                .readValue(oldJson, PublicPortfolioDto.class);
        assertNotNull(parsed.themeOptions());
        assertTrue(parsed.themeOptions().isEmpty(),
                "missing themeOptions normalizes to an empty map");

        // And through the public read path with a stored pre-Phase-5 payload.
        portfolioService.publish(alice.getId());
        publications.get(publications.size() - 1).setPayload(oldJson);
        PublicPortfolioDto served = portfolioService.getPublic("alice", "203.0.113.4", null);
        assertEquals("alice", served.username());
        assertTrue(served.themeOptions().isEmpty());
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    private Template addTemplate(String key, String name, String category,
                                 TemplatePricingType pricing, BigDecimal price,
                                 TemplateStatus status, int sortOrder) {
        Template t = new Template();
        t.setId(UUID.randomUUID());
        t.setKey(key);
        t.setName(name);
        t.setCategory(category);
        t.setDescription(name + " description.");
        t.setPricingType(pricing);
        t.setPriceAmount(price);
        t.setCurrency("INR");
        t.setStatus(status);
        t.setVersion(1);
        t.setCompatibility("Showcase sections v1");
        t.setSortOrder(sortOrder);
        templates.put(key, t);
        return t;
    }

    private Project project(String title, String slug) {
        Project project = new Project();
        project.setId(UUID.randomUUID());
        project.setOwnerId(alice.getId());
        project.setTitle(title);
        project.setSlug(slug);
        project.setShortSummary("summary");
        project.setFullDescription("description");
        return project;
    }

    private AdminTemplateRequest adminRequest(String key, String name,
                                              TemplatePricingType pricing, BigDecimal price) {
        return new AdminTemplateRequest(key, name, null, null, null, pricing, price,
                null, null, null);
    }

    private Authentication adminAuth() {
        AdminUser admin = new AdminUser();
        admin.setId(UUID.randomUUID());
        admin.setUsername("root");
        admin.setEmail("root@example.com");
        admin.setPasswordHash("hash");
        admin.setActive(true);
        UserPrincipal principal = UserPrincipal.create(admin);
        return new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
    }

    private Authentication userAuth() {
        UserPrincipal principal = UserPrincipal.create(alice);
        return new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
    }
}
