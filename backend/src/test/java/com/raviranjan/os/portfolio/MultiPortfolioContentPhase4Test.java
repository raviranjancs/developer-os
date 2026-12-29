package com.raviranjan.os.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.BillingEnums.SubscriptionStatus;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.me.MeProjectDto;
import com.raviranjan.os.dto.showcase.PortfolioDtos.CreatePortfolioRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.PortfolioLimitException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.*;
import com.raviranjan.os.service.security.ContactModerationService;
import com.raviranjan.os.service.security.ContactRateLimiter;
import com.raviranjan.os.service.security.ContactValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * VEYRA Phase 4: per-portfolio content isolation, entitlement limits,
 * downgrade locking, deep-copy duplicate and per-portfolio snapshots.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MultiPortfolioContentPhase4Test {

    @Mock UserRepository userRepository;
    @Mock ProfileRepository profileRepository;
    @Mock PortfolioRepository portfolioRepository;
    @Mock PortfolioPublicationRepository publicationRepository;
    @Mock ContactInquiryRepository contactInquiryRepository;
    @Mock AnalyticsEventRepository analyticsEventRepository;
    @Mock SubscriptionRepository subscriptionRepository;
    @Mock TemplateRepository templateRepository;
    @Mock ProjectRepository projectRepository;

    final Map<UUID, User> users = new HashMap<>();
    final List<Profile> profiles = new ArrayList<>();
    final List<Portfolio> portfolios = new ArrayList<>();
    final List<PortfolioPublication> publications = new ArrayList<>();
    final List<Project> projects = new ArrayList<>();
    final Set<UUID> premiumUsers = new HashSet<>();

    PortfolioService service;
    PortfolioScopeService scopeService;
    User alice;
    User bob;

    @BeforeEach
    void setUp() {
        alice = addUser("alice");
        bob = addUser("bob");

        when(userRepository.findById(any())).thenAnswer(inv ->
                Optional.ofNullable(users.get(inv.getArgument(0))));
        when(userRepository.findByIdForUpdate(any())).thenAnswer(inv ->
                Optional.ofNullable(users.get(inv.getArgument(0))));
        when(userRepository.findByUsernameIgnoreCase(anyString())).thenAnswer(inv ->
                users.values().stream()
                        .filter(u -> u.getUsername().equalsIgnoreCase(inv.getArgument(0)))
                        .findFirst());
        when(profileRepository.findByOwnerId(any())).thenAnswer(inv ->
                profiles.stream().filter(p -> p.getOwnerId().equals(inv.getArgument(0))).findFirst());
        when(profileRepository.findByOwnerIdOrderByCreatedAtAsc(any())).thenAnswer(inv ->
                profiles.stream().filter(p -> p.getOwnerId().equals(inv.getArgument(0))).toList());
        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> {
            Profile p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            profiles.removeIf(x -> x.getId().equals(p.getId()));
            profiles.add(p);
            return p;
        });

        when(portfolioRepository.save(any(Portfolio.class))).thenAnswer(inv -> {
            Portfolio p = inv.getArgument(0);
            if (p.getId() == null) { p.setId(UUID.randomUUID()); p.setCreatedAt(Instant.now()); }
            p.setUpdatedAt(Instant.now());
            portfolios.removeIf(x -> x.getId().equals(p.getId()));
            portfolios.add(p);
            return p;
        });
        when(portfolioRepository.findByOwnerIdOrderByIsDefaultDescCreatedAtAsc(any()))
                .thenAnswer(inv -> portfolios.stream()
                        .filter(p -> p.getOwnerId().equals(inv.getArgument(0)))
                        .sorted(Comparator.comparing(Portfolio::isDefault).reversed()
                                .thenComparing(p -> p.getCreatedAt() == null
                                        ? Instant.EPOCH : p.getCreatedAt()))
                        .toList());
        when(portfolioRepository.findFirstByOwnerIdOrderByIsDefaultDescCreatedAtAsc(any()))
                .thenAnswer(inv -> portfolios.stream()
                        .filter(p -> p.getOwnerId().equals(inv.getArgument(0)))
                        .sorted(Comparator.comparing(Portfolio::isDefault).reversed())
                        .findFirst());
        when(portfolioRepository.findByIdAndOwnerId(any(), any())).thenAnswer(inv ->
                portfolios.stream().filter(p -> p.getId().equals(inv.getArgument(0))
                        && p.getOwnerId().equals(inv.getArgument(1))).findFirst());
        when(portfolioRepository.findByOwnerIdAndSlugIgnoreCase(any(), anyString()))
                .thenAnswer(inv -> portfolios.stream()
                        .filter(p -> p.getOwnerId().equals(inv.getArgument(0))
                                && ((String) inv.getArgument(1)).equalsIgnoreCase(
                                        p.getSlug() == null ? "main" : p.getSlug()))
                        .findFirst());
        when(portfolioRepository.existsByOwnerIdAndSlugIgnoreCase(any(), anyString()))
                .thenAnswer(inv -> portfolios.stream()
                        .anyMatch(p -> p.getOwnerId().equals(inv.getArgument(0))
                                && ((String) inv.getArgument(1)).equalsIgnoreCase(p.getSlug())));
        when(publicationRepository.save(any(PortfolioPublication.class))).thenAnswer(inv -> {
            PortfolioPublication pub = inv.getArgument(0);
            if (pub.getId() == null) pub.setId(UUID.randomUUID());
            publications.add(pub);
            return pub;
        });
        when(publicationRepository.findFirstByPortfolioIdOrderByPublishedAtDesc(any()))
                .thenAnswer(inv -> publications.stream()
                        .filter(pub -> pub.getPortfolioId().equals(inv.getArgument(0)))
                        .reduce((a, b) -> b));
        when(analyticsEventRepository.save(any(AnalyticsEvent.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(subscriptionRepository.findByUserIdOrderByCreatedAtDesc(any())).thenAnswer(inv -> {
            if (!premiumUsers.contains(inv.getArgument(0))) return List.of();
            Subscription s = new Subscription();
            s.setUserId(inv.getArgument(0));
            s.setPlanKey("pro-monthly");
            s.setStatus(SubscriptionStatus.ACTIVE);
            s.setCurrentPeriodEnd(Instant.now().plus(30, ChronoUnit.DAYS));
            return List.of(s);
        });
        when(projectRepository.save(any(Project.class))).thenAnswer(inv -> {
            Project p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            projects.removeIf(x -> x.getId().equals(p.getId()));
            projects.add(p);
            return p;
        });
        when(projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(any()))
                .thenAnswer(inv -> projects.stream()
                        .filter(p -> p.getOwnerId().equals(inv.getArgument(0)) && p.getDeletedAt() == null)
                        .toList());
        when(projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(any(), any())).thenAnswer(inv ->
                projects.stream().filter(p -> p.getId().equals(inv.getArgument(0))
                        && p.getOwnerId().equals(inv.getArgument(1)) && p.getDeletedAt() == null)
                        .findFirst());
        when(projectRepository.existsByOwnerIdAndSlug(any(), anyString())).thenAnswer(inv ->
                projects.stream().anyMatch(p -> p.getOwnerId().equals(inv.getArgument(0))
                        && ((String) inv.getArgument(1)).equals(p.getSlug())));

        PortfolioSnapshotBuilder builder = new PortfolioSnapshotBuilder(
                projectRepository, mock(ExperienceRepository.class),
                mock(EducationRepository.class), mock(SkillRepository.class),
                mock(AchievementRepository.class), mock(CertificationRepository.class),
                mock(SocialLinkRepository.class), mock(ArticleRepository.class),
                mock(LabExperimentRepository.class), mock(ResearchRepository.class),
                mock(DsaProblemRepository.class), mock(DsaNoteRepository.class),
                mock(ContributionStoryRepository.class),
                mock(IntegrationAccountRepository.class));
        TemplateService templateService = new TemplateService(templateRepository,
                mock(TemplateVersionRepository.class),
                mock(UserTemplatePreferenceRepository.class),
                portfolioRepository, mock(AuditLogRepository.class),
                new DefaultTemplateEntitlementService(
                        mock(EntitlementRepository.class), subscriptionRepository));
        service = new PortfolioService(userRepository, profileRepository,
                portfolioRepository, publicationRepository, contactInquiryRepository,
                analyticsEventRepository, builder, new ContactValidator(),
                new ContactRateLimiter(null, 100, 600),
                mock(ContactModerationService.class), templateService, new ObjectMapper());
        scopeService = new PortfolioScopeService(portfolioRepository, templateService::isPremium);
        service.setScopeService(scopeService);
    }

    @AfterEach
    void tearDown() { PortfolioContext.clear(); }

    private User addUser(String username) {
        User u = new User();
        u.setId(UUID.randomUUID());
        u.setUsername(username);
        u.setEmail(username + "@example.com");
        u.setStatus(UserStatus.ACTIVE);
        users.put(u.getId(), u);
        Profile profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(u.getId());
        profile.setFullName(username + " Full");
        profile.setHeadline("Engineer");
        profile.setBio("");
        profiles.add(profile);
        return u;
    }

    private MeProjectDto projectDto(String title) {
        MeProjectDto dto = new MeProjectDto();
        dto.setTitle(title);
        return dto;
    }

    @Test
    void contentIsIsolatedPerPortfolioAndLegacyBelongsToDefault() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        UUID defaultId = service.listPortfolios(alice.getId()).portfolios().get(0).id();
        var second = service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Design", "design", null, null));

        MeService me = new MeService(userRepository, profileRepository, projectRepository);
        // Legacy row (portfolio_id null) written before Phase 4.
        Project legacy = new Project();
        legacy.setId(UUID.randomUUID());
        legacy.setOwnerId(alice.getId());
        legacy.setTitle("Legacy");
        legacy.setSlug("legacy");
        projects.add(legacy);

        PortfolioContext.set(scopeService.resolve(alice.getId(), null, true));
        assertEquals(defaultId, PortfolioContext.get().portfolioId());
        me.createProject(alice.getId(), projectDto("Main project"));
        assertEquals(List.of("Legacy", "Main project"),
                me.listProjects(alice.getId()).stream().map(MeProjectDto::getTitle).toList());

        PortfolioContext.set(scopeService.resolve(alice.getId(), second.id().toString(), true));
        assertTrue(me.listProjects(alice.getId()).isEmpty(),
                "second portfolio must not see default/legacy content");
        var designProject = me.createProject(alice.getId(), projectDto("Design project"));
        assertEquals(List.of("Design project"),
                me.listProjects(alice.getId()).stream().map(MeProjectDto::getTitle).toList());
        // Cross-portfolio id is a 404, like cross-user.
        UUID legacyId = legacy.getId();
        assertThrows(ResourceNotFoundException.class,
                () -> me.getProject(alice.getId(), legacyId));

        PortfolioContext.set(scopeService.resolve(alice.getId(), null, false));
        assertThrows(ResourceNotFoundException.class,
                () -> me.getProject(alice.getId(), designProject.getId()));
        assertEquals(2, me.listProjects(alice.getId()).size());
    }

    @Test
    void scopeResolutionRejectsCrossUserAndMalformedHeader() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        UUID alicePortfolio = service.listPortfolios(alice.getId()).portfolios().get(0).id();
        assertThrows(ResourceNotFoundException.class,
                () -> scopeService.resolve(bob.getId(), alicePortfolio.toString(), false));
        assertThrows(BadRequestException.class,
                () -> scopeService.resolve(alice.getId(), "not-a-uuid", false));
    }

    @Test
    void downgradeLocksExtrasHidesPublicAndReupgradeRestores() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        var second = service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Design", "design", null, null));
        // Create seeded a profile copy; rename it for this portfolio.
        profiles.stream().filter(p -> second.id().equals(p.getPortfolioId()))
                .findFirst().orElseThrow().setFullName("Alice Design");
        service.publishPortfolio(alice.getId(), second.id());
        assertEquals("Alice Design",
                service.getPublic("alice", "design", "127.0.0.1", null).profile().fullName());

        // Downgrade: premium lost -> extra LOCKED, content preserved.
        premiumUsers.remove(alice.getId());
        assertEquals(1, service.reconcilePortfolios(alice.getId()));
        Portfolio locked = portfolios.stream()
                .filter(p -> p.getId().equals(second.id())).findFirst().orElseThrow();
        assertEquals(PortfolioStatus.LOCKED, locked.getStatus());
        assertEquals(PortfolioStatus.PUBLISHED, locked.getStatusBeforeLock());
        // Public hidden, publish/edit blocked, owner read allowed.
        assertThrows(ResourceNotFoundException.class,
                () -> service.getPublic("alice", "design", "127.0.0.1", null));
        var publishEx = assertThrows(PortfolioLimitException.class,
                () -> service.publishPortfolio(alice.getId(), second.id()));
        assertEquals("PREMIUM_REQUIRED", publishEx.getCode());
        PortfolioContext.set(scopeService.resolve(alice.getId(), second.id().toString(), false));
        assertTrue(PortfolioContext.get().locked());
        MeService me = new MeService(userRepository, profileRepository, projectRepository);
        assertTrue(me.listProjects(alice.getId()).isEmpty()); // read allowed
        var editEx = assertThrows(PortfolioLimitException.class,
                () -> me.createProject(alice.getId(), projectDto("Nope")));
        assertEquals("PREMIUM_REQUIRED", editEx.getCode());
        PortfolioContext.clear();
        // Default portfolio stays live and editable on Free.
        assertEquals("alice Full",
                service.getPublic("alice", null, "127.0.0.1", null).profile().fullName());

        // Re-upgrade unlocks and restores PUBLISHED.
        premiumUsers.add(alice.getId());
        assertEquals(1, service.reconcilePortfolios(alice.getId()));
        assertEquals(PortfolioStatus.PUBLISHED, locked.getStatus());
        assertEquals("Alice Design",
                service.getPublic("alice", "design", "127.0.0.1", null).profile().fullName());
    }

    @Test
    void reservedSlugsAndCreateUsesUserRowLock() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        // "articles" (Phase 8A public article route /u/{username}/articles/{slug})
        // is reserved alongside the older resume/posts sub-routes, on
        // create (explicit or name-derived slug) and on rename.
        for (String slug : List.of("resume", "posts", "articles", "Articles")) {
            assertThrows(BadRequestException.class, () -> service.createPortfolio(alice.getId(),
                    new CreatePortfolioRequest("X", slug, null, null)));
        }
        assertThrows(BadRequestException.class, () -> service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Articles", null, null, null)));
        var design = service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Design", "design", null, null));
        assertThrows(BadRequestException.class, () -> service.updatePortfolio(alice.getId(),
                design.id(), new com.raviranjan.os.dto.showcase.PortfolioDtos
                        .UpdatePortfolioRequest(null, "articles", null, null, null)));
        verify(userRepository, atLeastOnce()).findByIdForUpdate(alice.getId());
    }

    @Test
    void freeLimitAndSoftDeleteFreesSlot() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        var second = service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Design", "design", null, null));
        premiumUsers.remove(alice.getId());
        service.reconcilePortfolios(alice.getId());
        // Locked portfolio can be deleted (soft) even on Free.
        service.deletePortfolio(alice.getId(), second.id());
        assertEquals(1, service.listPortfolios(alice.getId()).count());
        assertThrows(ResourceNotFoundException.class,
                () -> service.getPortfolio(alice.getId(), second.id()));
        // Slug is reusable after soft delete once premium again.
        premiumUsers.add(alice.getId());
        var recreated = service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Design 2", "design", null, null));
        assertEquals("design", recreated.slug());
    }

    @Test
    void duplicateDeepCopiesContentWithRemappedRelations() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        UUID defaultId = service.listPortfolios(alice.getId()).portfolios().get(0).id();

        // Source content in the default portfolio.
        SkillCategory category = new SkillCategory();
        category.setId(UUID.randomUUID());
        category.setOwnerId(alice.getId());
        category.setPortfolioId(defaultId);
        category.setName("Languages");
        category.setSlug("languages");
        Skill skill = new Skill();
        skill.setId(UUID.randomUUID());
        skill.setOwnerId(alice.getId());
        skill.setPortfolioId(defaultId);
        skill.setName("Java");
        skill.setCategory(category);
        Project project = new Project();
        project.setId(UUID.randomUUID());
        project.setOwnerId(alice.getId());
        project.setPortfolioId(defaultId);
        project.setTitle("Main project");
        project.setSlug("main-project");
        project.setTechnologies(new HashSet<>(Set.of(skill)));
        projects.add(project);
        Article article = new Article();
        article.setId(UUID.randomUUID());
        article.setOwnerId(alice.getId());
        article.setPortfolioId(defaultId);
        article.setTitle("Post");
        article.setSlug("post");
        article.setContent("body");

        List<SkillCategory> savedCategories = new ArrayList<>();
        List<Skill> savedSkills = new ArrayList<>();
        List<Article> savedArticles = new ArrayList<>();
        List<Profile> savedProfiles = new ArrayList<>();
        List<SocialLink> savedLinks = new ArrayList<>();

        ProfileRepository profileRepo = mock(ProfileRepository.class);
        when(profileRepo.findByOwnerIdOrderByCreatedAtAsc(alice.getId()))
                .thenReturn(new ArrayList<>(profiles));
        when(profileRepo.save(any(Profile.class))).thenAnswer(inv -> {
            Profile p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            savedProfiles.add(p);
            return p;
        });
        SkillCategoryRepository categoryRepo = mock(SkillCategoryRepository.class);
        when(categoryRepo.findByOwnerIdOrderByDisplayOrderAscCreatedAtAsc(alice.getId()))
                .thenReturn(List.of(category));
        when(categoryRepo.save(any(SkillCategory.class))).thenAnswer(inv -> {
            SkillCategory c = inv.getArgument(0);
            if (c.getId() == null) c.setId(UUID.randomUUID());
            savedCategories.add(c);
            return c;
        });
        SkillRepository skillRepo = mock(SkillRepository.class);
        when(skillRepo.findByOwnerIdOrderByDisplayOrderAscNameAsc(alice.getId()))
                .thenReturn(List.of(skill));
        when(skillRepo.save(any(Skill.class))).thenAnswer(inv -> {
            Skill s = inv.getArgument(0);
            if (s.getId() == null) s.setId(UUID.randomUUID());
            savedSkills.add(s);
            return s;
        });
        ArticleRepository articleRepo = mock(ArticleRepository.class);
        when(articleRepo.findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(alice.getId()))
                .thenReturn(List.of(article));
        when(articleRepo.existsBySlug(anyString())).thenReturn(false);
        when(articleRepo.save(any(Article.class))).thenAnswer(inv -> {
            Article a = inv.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            savedArticles.add(a);
            return a;
        });
        SocialLinkRepository linkRepo = mock(SocialLinkRepository.class);
        when(linkRepo.findByProfileIdOrderByDisplayOrderAscCreatedAtAsc(any())).thenReturn(List.of());
        when(linkRepo.save(any(SocialLink.class))).thenAnswer(inv -> {
            SocialLink l = inv.getArgument(0);
            if (l.getId() == null) l.setId(UUID.randomUUID());
            savedLinks.add(l);
            return l;
        });

        PortfolioContentCopier copier = new PortfolioContentCopier(
                profileRepo, projectRepository, categoryRepo, skillRepo,
                mock(ExperienceRepository.class), mock(EducationRepository.class),
                mock(AchievementRepository.class), mock(CertificationRepository.class),
                articleRepo, mock(LabExperimentRepository.class), mock(ResearchRepository.class),
                mock(DsaProblemRepository.class), mock(DsaNoteRepository.class),
                mock(ContributionStoryRepository.class), mock(HomepageSectionRepository.class),
                mock(SiteSettingRepository.class), mock(AiConfigurationRepository.class),
                linkRepo, mock(UserAvatarRepository.class),
                mock(ProjectMilestoneRepository.class), mock(ProjectTaskRepository.class),
                mock(ProjectDecisionRepository.class), mock(ProjectChangelogRepository.class));
        service.setContentCopier(copier);

        var copy = service.duplicatePortfolio(alice.getId(), defaultId);
        assertNotEquals(defaultId, copy.id());
        // Project copied with new id, same slug, stamped to copy, tech remapped.
        Project copiedProject = projects.stream()
                .filter(p -> copy.id().equals(p.getPortfolioId())).findFirst().orElseThrow();
        assertNotEquals(project.getId(), copiedProject.getId());
        assertEquals("main-project", copiedProject.getSlug());
        assertEquals(1, savedSkills.size());
        assertEquals(copy.id(), savedSkills.get(0).getPortfolioId());
        assertEquals(savedCategories.get(0).getId(), savedSkills.get(0).getCategory().getId());
        assertEquals(Set.of(savedSkills.get(0).getId()),
                copiedProject.getTechnologies().stream().map(Skill::getId)
                        .collect(java.util.stream.Collectors.toSet()));
        // Article slug suffixed (globally unique), profile copied.
        assertEquals("post-copy", savedArticles.get(0).getSlug());
        assertEquals(copy.id(), savedArticles.get(0).getPortfolioId());
        assertEquals(1, savedProfiles.size());
        assertEquals(copy.id(), savedProfiles.get(0).getPortfolioId());
    }

    @Test
    void snapshotBuildsPerPortfolioContentOnly() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        UUID defaultId = service.listPortfolios(alice.getId()).portfolios().get(0).id();
        var second = service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Design", "design", null, null));

        Project main = new Project();
        main.setId(UUID.randomUUID());
        main.setOwnerId(alice.getId());
        main.setPortfolioId(defaultId);
        main.setTitle("Main project");
        main.setSlug("main-project");
        main.setShortSummary("");
        main.setFullDescription("");
        projects.add(main);
        Project design = new Project();
        design.setId(UUID.randomUUID());
        design.setOwnerId(alice.getId());
        design.setPortfolioId(second.id());
        design.setTitle("Design project");
        design.setSlug("design-project");
        design.setShortSummary("");
        design.setFullDescription("");
        projects.add(design);

        service.publishPortfolio(alice.getId(), second.id());
        var publicDesign = service.getPublic("alice", "design", "127.0.0.1", null);
        assertEquals(List.of("Design project"),
                publicDesign.projects().stream().map(p -> p.title()).toList());
        service.publish(alice.getId());
        var publicMain = service.getPublic("alice", null, "127.0.0.1", null);
        assertEquals(List.of("Main project"),
                publicMain.projects().stream().map(p -> p.title()).toList());
    }
}
