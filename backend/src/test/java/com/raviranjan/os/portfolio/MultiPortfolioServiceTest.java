package com.raviranjan.os.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.domain.enums.BillingEnums.SubscriptionStatus;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.showcase.PortfolioDtos.CreatePortfolioRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.UpdatePortfolioRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.PortfolioLimitException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.*;
import com.raviranjan.os.service.DefaultTemplateEntitlementService;
import com.raviranjan.os.service.PortfolioService;
import com.raviranjan.os.service.PortfolioSnapshotBuilder;
import com.raviranjan.os.service.TemplateService;
import com.raviranjan.os.service.security.ContactModerationService;
import com.raviranjan.os.service.security.ContactRateLimiter;
import com.raviranjan.os.service.security.ContactValidator;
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

/** Phase 11: premium multi-portfolio limits, isolation, slugs, public routes. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MultiPortfolioServiceTest {

    @Mock UserRepository userRepository;
    @Mock ProfileRepository profileRepository;
    @Mock PortfolioRepository portfolioRepository;
    @Mock PortfolioPublicationRepository publicationRepository;
    @Mock ContactInquiryRepository contactInquiryRepository;
    @Mock AnalyticsEventRepository analyticsEventRepository;
    @Mock SubscriptionRepository subscriptionRepository;
    @Mock TemplateRepository templateRepository;

    final Map<UUID, User> users = new HashMap<>();
    final Map<UUID, Profile> profiles = new HashMap<>();
    final List<Portfolio> portfolios = new ArrayList<>();
    final List<PortfolioPublication> publications = new ArrayList<>();
    final Set<UUID> premiumUsers = new HashSet<>();

    PortfolioService service;
    User alice;
    User bob;

    @BeforeEach
    void setUp() {
        alice = addUser("alice");
        bob = addUser("bob");

        when(userRepository.findById(any())).thenAnswer(inv ->
                Optional.ofNullable(users.get(inv.getArgument(0))));
        when(userRepository.findByUsernameIgnoreCase(anyString())).thenAnswer(inv ->
                users.values().stream()
                        .filter(u -> u.getUsername().equalsIgnoreCase(inv.getArgument(0)))
                        .findFirst());
        when(profileRepository.findByOwnerId(any())).thenAnswer(inv ->
                Optional.ofNullable(profiles.get(inv.getArgument(0))));
        // Phase 4: per-portfolio profiles (create seeds a profile copy).
        java.util.List<Profile> extraProfiles = new ArrayList<>();
        when(profileRepository.findByOwnerIdOrderByCreatedAtAsc(any())).thenAnswer(inv -> {
            java.util.List<Profile> all = new ArrayList<>();
            Profile main = profiles.get(inv.getArgument(0));
            if (main != null) all.add(main);
            extraProfiles.stream()
                    .filter(p -> p.getOwnerId().equals(inv.getArgument(0)))
                    .forEach(all::add);
            return all;
        });
        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> {
            Profile p = inv.getArgument(0);
            if (p.getId() == null) p.setId(UUID.randomUUID());
            extraProfiles.removeIf(x -> x.getId().equals(p.getId()));
            extraProfiles.add(p);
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
        when(portfolioRepository.findFirstByOwnerIdOrderByIsDefaultDescCreatedAtAsc(any()))
                .thenAnswer(inv -> portfolios.stream()
                        .filter(p -> p.getOwnerId().equals(inv.getArgument(0)))
                        .sorted(Comparator.comparing(Portfolio::isDefault).reversed())
                        .findFirst());
        when(portfolioRepository.findByOwnerIdOrderByIsDefaultDescCreatedAtAsc(any()))
                .thenAnswer(inv -> portfolios.stream()
                        .filter(p -> p.getOwnerId().equals(inv.getArgument(0))).toList());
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
        when(portfolioRepository.countByOwnerId(any())).thenAnswer(inv ->
                portfolios.stream().filter(p -> p.getOwnerId().equals(inv.getArgument(0))).count());
        doAnswer(inv -> {
            Portfolio p = inv.getArgument(0);
            portfolios.removeIf(x -> x.getId().equals(p.getId()));
            return null;
        }).when(portfolioRepository).delete(any(Portfolio.class));
        when(portfolioRepository.findByStatusOrderByPublishedAtDesc(any())).thenAnswer(inv ->
                portfolios.stream().filter(p -> p.getStatus() == inv.getArgument(0)).toList());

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

        PortfolioSnapshotBuilder builder = new PortfolioSnapshotBuilder(
                mock(ProjectRepository.class), mock(ExperienceRepository.class),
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
    }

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
        profiles.put(u.getId(), profile);
        return u;
    }

    @Test
    void freeUserCannotCreateSecondPortfolio() {
        service.publish(alice.getId());
        var ex = assertThrows(PortfolioLimitException.class, () ->
                service.createPortfolio(alice.getId(),
                        new CreatePortfolioRequest("Second", "second", null, null)));
        assertEquals("PREMIUM_REQUIRED", ex.getCode());
        var list = service.listPortfolios(alice.getId());
        assertEquals(1, list.limit());
        assertFalse(list.premium());
    }

    @Test
    void premiumUserCreatesUpToFiveThenLimit() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        for (int i = 2; i <= 5; i++) {
            var created = service.createPortfolio(alice.getId(),
                    new CreatePortfolioRequest("Portfolio " + i, "p" + i, null, null));
            assertEquals("/u/alice/p" + i, created.publicUrl());
            assertFalse(created.isDefault());
        }
        var ex = assertThrows(PortfolioLimitException.class, () ->
                service.createPortfolio(alice.getId(),
                        new CreatePortfolioRequest("Sixth", "p6", null, null)));
        assertEquals("PORTFOLIO_LIMIT_REACHED", ex.getCode());
        assertEquals(5, service.listPortfolios(alice.getId()).count());
    }

    @Test
    void slugUniquenessReservedAndIsolation() {
        premiumUsers.add(alice.getId());
        premiumUsers.add(bob.getId());
        service.publish(alice.getId());
        var created = service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Design", "design", null, null));
        assertThrows(BadRequestException.class, () ->
                service.createPortfolio(alice.getId(),
                        new CreatePortfolioRequest("Design 2", "design", null, null)));
        assertThrows(BadRequestException.class, () ->
                service.createPortfolio(alice.getId(),
                        new CreatePortfolioRequest("Admin", "admin", null, null)));
        // Same slug is fine for another owner; cross-user access is 404.
        service.publish(bob.getId());
        assertEquals("design", service.createPortfolio(bob.getId(),
                new CreatePortfolioRequest("Design", "design", null, null)).slug());
        assertThrows(ResourceNotFoundException.class, () ->
                service.getPortfolio(bob.getId(), created.id()));
        assertThrows(ResourceNotFoundException.class, () ->
                service.deletePortfolio(bob.getId(), created.id()));
    }

    @Test
    void publicSlugResolutionAndDefaultCompat() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        var second = service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Design", "design", null, null));

        // Unpublished additional portfolio is 404; default route still works.
        assertThrows(ResourceNotFoundException.class, () ->
                service.getPublic("alice", "design", "127.0.0.1", null));
        assertEquals("alice", service.getPublic("alice", "127.0.0.1", null).username());
        assertEquals("main",
                service.getPublic("alice", "main", "127.0.0.1", null).portfolioSlug());

        service.publishPortfolio(alice.getId(), second.id());
        var page = service.getPublic("alice", "design", "127.0.0.1", null);
        assertEquals("design", page.portfolioSlug());
        assertEquals("Design", page.portfolioName());

        // Unpublishing the second does not touch the default.
        service.unpublishPortfolio(alice.getId(), second.id());
        assertThrows(ResourceNotFoundException.class, () ->
                service.getPublic("alice", "design", "127.0.0.1", null));
        assertEquals("alice", service.getPublic("alice", "127.0.0.1", null).username());
    }

    @Test
    void duplicateAndDeleteRules() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        UUID defaultId = service.listPortfolios(alice.getId()).portfolios().get(0).id();
        assertThrows(BadRequestException.class, () ->
                service.deletePortfolio(alice.getId(), defaultId));
        var copy = service.duplicatePortfolio(alice.getId(), defaultId);
        assertEquals("main-portfolio-copy", copy.slug());
        service.deletePortfolio(alice.getId(), copy.id());
        assertEquals(1, service.listPortfolios(alice.getId()).count());
    }

    @Test
    void makeDefaultSwapsPublicRoute() {
        premiumUsers.add(alice.getId());
        service.publish(alice.getId());
        var second = service.createPortfolio(alice.getId(),
                new CreatePortfolioRequest("Design", "design", null, null));
        service.publishPortfolio(alice.getId(), second.id());
        var updated = service.updatePortfolio(alice.getId(), second.id(),
                new UpdatePortfolioRequest(null, null, null, null, true));
        assertTrue(updated.isDefault());
        assertEquals("/u/alice", updated.publicUrl());
        assertEquals("design",
                service.getPublic("alice", "127.0.0.1", null).portfolioSlug());
    }
}
