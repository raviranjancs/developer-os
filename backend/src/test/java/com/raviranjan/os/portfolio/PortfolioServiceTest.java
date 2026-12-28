package com.raviranjan.os.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.domain.entity.AnalyticsEvent;
import com.raviranjan.os.domain.entity.ContactInquiry;
import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.PortfolioPublication;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.showcase.PortfolioDtos.InboxStatusUpdateRequest;
import com.raviranjan.os.dto.showcase.PortfolioDtos.PublicContactRequest;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.exception.BadRequestException;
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
import com.raviranjan.os.service.DefaultTemplateEntitlementService;
import com.raviranjan.os.service.PortfolioService;
import com.raviranjan.os.service.TemplateService;
import com.raviranjan.os.service.PortfolioSnapshotBuilder;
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
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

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
 * Phase 4 public portfolio engine: snapshot publish semantics, private
 * fields, cache isolation/invalidation, public contact + owner inbox,
 * sitemap and page-view analytics. Service-level Mockito style with
 * stateful fake repositories, like MeContentServiceTest.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PortfolioServiceTest {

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
    final List<PortfolioPublication> publications = new ArrayList<>();
    final List<ContactInquiry> inquiries = new ArrayList<>();
    final List<AnalyticsEvent> analytics = new ArrayList<>();

    PortfolioService service;
    User alice;
    User bob;
    Profile aliceProfile;

    @BeforeEach
    void setUp() {
        alice = addUser("alice", "alice-account@example.com");
        bob = addUser("bob", "bob-account@example.com");
        aliceProfile = addProfile(alice, "Alice A", "Backend Engineer");
        aliceProfile.setBio("Builds APIs");
        aliceProfile.setEmail("alice-public@example.com");
        aliceProfile.setPhone("+91-9999999999");
        addProfile(bob, "Bob B", "Frontend Developer");

        when(userRepository.findById(any())).thenAnswer(inv ->
                Optional.ofNullable(users.get(inv.getArgument(0))));
        when(userRepository.findByUsernameIgnoreCase(anyString())).thenAnswer(inv ->
                users.values().stream()
                        .filter(u -> u.getUsername().equalsIgnoreCase(inv.getArgument(0)))
                        .findFirst());
        when(userRepository.findAllById(any())).thenAnswer(inv -> {
            List<User> found = new ArrayList<>();
            for (UUID id : (Iterable<UUID>) inv.getArgument(0)) {
                if (users.containsKey(id)) found.add(users.get(id));
            }
            return found;
        });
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
        when(portfolioRepository.findByStatusOrderByPublishedAtDesc(any())).thenAnswer(inv ->
                portfolios.values().stream()
                        .filter(p -> p.getStatus() == inv.getArgument(0)).toList());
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
        when(contactInquiryRepository.save(any(ContactInquiry.class))).thenAnswer(inv -> {
            ContactInquiry inq = inv.getArgument(0);
            if (inq.getId() == null) {
                inq.setId(UUID.randomUUID());
                inq.setCreatedAt(Instant.now());
                inquiries.add(inq);
            }
            inq.setUpdatedAt(Instant.now());
            return inq;
        });
        when(contactInquiryRepository.countByOwnerIdAndMessageHashAndDeletedAtIsNull(any(), anyString()))
                .thenAnswer(inv -> inquiries.stream()
                        .filter(i -> i.getOwnerId().equals(inv.getArgument(0))
                                && inv.getArgument(1).equals(i.getMessageHash())).count());
        when(contactInquiryRepository.findByOwnerIdAndDeletedAtIsNull(any(), any(Pageable.class)))
                .thenAnswer(inv -> inboxPage(inv.getArgument(0), null, inv.getArgument(1)));
        when(contactInquiryRepository.findByOwnerIdAndStatusAndDeletedAtIsNull(any(), any(), any(Pageable.class)))
                .thenAnswer(inv -> inboxPage(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2)));
        when(contactInquiryRepository.findByOwnerIdAndSourceAndDeletedAtIsNull(any(), anyString(), any(Pageable.class)))
                .thenAnswer(inv -> inboxPage(inv.getArgument(0), null, inv.getArgument(1), inv.getArgument(2)));
        when(contactInquiryRepository.findByOwnerIdAndStatusAndSourceAndDeletedAtIsNull(any(), any(), anyString(), any(Pageable.class)))
                .thenAnswer(inv -> inboxPage(inv.getArgument(0), inv.getArgument(1), inv.getArgument(2), inv.getArgument(3)));
        when(contactInquiryRepository.findByIdAndOwnerIdAndDeletedAtIsNull(any(), any()))
                .thenAnswer(inv -> inquiries.stream()
                        .filter(i -> i.getId().equals(inv.getArgument(0))
                                && i.getOwnerId().equals(inv.getArgument(1))
                                && i.getDeletedAt() == null).findFirst());
        when(analyticsEventRepository.save(any(AnalyticsEvent.class))).thenAnswer(inv -> {
            AnalyticsEvent event = inv.getArgument(0);
            analytics.add(event);
            return event;
        });
        when(moderationService.moderateSubmission(anyString(), anyString(), anyString(),
                anyBoolean(), anyBoolean(), anyInt()))
                .thenReturn(new ContactModerationService.ModerationResult(
                        "GENUINE_INQUIRY", false, false, false, 0.9,
                        "Looks genuine", "REVIEW", "APPROVED", false));

        PortfolioSnapshotBuilder builder = new PortfolioSnapshotBuilder(
                projectRepository, experienceRepository, educationRepository, skillRepository,
                achievementRepository, certificationRepository, socialLinkRepository,
                articleRepository, labRepository, researchRepository, dsaProblemRepository,
                dsaNoteRepository, storyRepository, integrationRepository);
        service = new PortfolioService(
                userRepository, profileRepository, portfolioRepository, publicationRepository,
                contactInquiryRepository, analyticsEventRepository, builder,
                new ContactValidator(), new ContactRateLimiter(null, 100, 600),
                moderationService,
                // Empty registry: publish falls back to showcase-default (Phase 5).
                new TemplateService(templateRepository, templateVersionRepository,
                        preferenceRepository, portfolioRepository, auditLogRepository,
                        new DefaultTemplateEntitlementService(
                                org.mockito.Mockito.mock(com.raviranjan.os.repository.EntitlementRepository.class),
                                org.mockito.Mockito.mock(com.raviranjan.os.repository.SubscriptionRepository.class))),
                new ObjectMapper());
    }

    // ---------------------------------------------------------------
    // Publish / public visibility
    // ---------------------------------------------------------------

    @Test
    void statusDefaultsToDraftWithReservedPublicUrl() {
        var status = service.getStatus(alice.getId());
        assertEquals("DRAFT", status.status());
        assertEquals("showcase-default", status.templateKey());
        assertNull(status.publishedAt());
        assertEquals("/u/alice", status.publicUrl());
    }

    @Test
    void publishMakesSnapshotPublicCaseInsensitively() {
        projects.put(alice.getId(), new ArrayList<>(List.of(project("Alpha", "alpha"))));
        var status = service.publish(alice.getId());
        assertEquals("PUBLISHED", status.status());
        assertNotNull(status.publishedAt());

        PublicPortfolioDto payload = service.getPublic("ALICE", "203.0.113.1", null);
        assertEquals("alice", payload.username());
        assertEquals("showcase-default", payload.templateKey());
        assertNotNull(payload.publishedAt());
        assertEquals("Alice A", payload.profile().fullName());
        assertEquals("Backend Engineer", payload.profile().headline());
        assertEquals(1, payload.projects().size());
        assertEquals("Alpha", payload.projects().get(0).title());
        assertTrue(payload.experiences().isEmpty());
        assertTrue(payload.socialLinks().isEmpty());
    }

    @Test
    void draftEditsStayPrivateUntilRepublish() {
        service.publish(alice.getId());
        aliceProfile.setHeadline("Staff Engineer (draft)");
        projects.put(alice.getId(), new ArrayList<>(List.of(project("Secret Draft", "secret"))));

        PublicPortfolioDto before = service.getPublic("alice", "203.0.113.2", null);
        assertEquals("Backend Engineer", before.profile().headline());
        assertTrue(before.projects().isEmpty(), "draft project must not leak");

        service.publish(alice.getId());
        PublicPortfolioDto after = service.getPublic("alice", "203.0.113.3", null);
        assertEquals("Staff Engineer (draft)", after.profile().headline());
        assertEquals(1, after.projects().size());
    }

    @Test
    void previewShowsDraftWithoutPublishing() {
        aliceProfile.setHeadline("Preview Headline");
        PublicPortfolioDto preview = service.preview(alice.getId());
        assertEquals("Preview Headline", preview.profile().headline());
        assertNull(preview.publishedAt());
        assertThrows(ResourceNotFoundException.class,
                () -> service.getPublic("alice", "203.0.113.4", null));
    }

    @Test
    void unpublishAndUnknownAndSuspendedAre404() {
        assertThrows(ResourceNotFoundException.class,
                () -> service.getPublic("nobody", "203.0.113.5", null));
        assertThrows(ResourceNotFoundException.class,
                () -> service.getPublic("alice", "203.0.113.5", null)); // never published

        service.publish(alice.getId());
        service.unpublish(alice.getId());
        assertEquals("DRAFT", service.getStatus(alice.getId()).status());
        assertThrows(ResourceNotFoundException.class,
                () -> service.getPublic("alice", "203.0.113.5", null));

        service.publish(alice.getId());
        alice.setStatus(UserStatus.SUSPENDED);
        assertThrows(BadRequestException.class, () -> service.publish(alice.getId()));
        // Unpublish clears the cache; a suspended user is then a plain 404.
        service.unpublish(alice.getId());
        assertThrows(ResourceNotFoundException.class,
                () -> service.getPublic("alice", "203.0.113.5", null));
    }

    @Test
    void publishRequiresFullNameAndHeadline() {
        aliceProfile.setHeadline("  ");
        BadRequestException ex = assertThrows(BadRequestException.class,
                () -> service.publish(alice.getId()));
        assertTrue(ex.getMessage().contains("full name and a headline"));

        profiles.remove(bob.getId());
        assertThrows(BadRequestException.class, () -> service.publish(bob.getId()));
        assertTrue(publications.isEmpty());
    }

    // ---------------------------------------------------------------
    // Private fields
    // ---------------------------------------------------------------

    @Test
    void privateFieldsNeverPublicAndEmailIsOptIn() throws Exception {
        service.publish(alice.getId());
        PublicPortfolioDto hidden = service.getPublic("alice", "203.0.113.6", null);
        assertNull(hidden.profile().email(), "email_public=false must hide email");
        String json = new ObjectMapper().findAndRegisterModules().writeValueAsString(hidden);
        assertFalse(json.contains("9999999999"), "phone must never be public");
        assertFalse(json.contains("alice-public@example.com"));
        assertFalse(json.contains("alice-account@example.com"));
        assertFalse(json.contains(alice.getId().toString()), "no account ids public");

        aliceProfile.setEmailPublic(true);
        service.publish(alice.getId());
        PublicPortfolioDto shown = service.getPublic("alice", "203.0.113.7", null);
        assertEquals("alice-public@example.com", shown.profile().email());
    }

    // ---------------------------------------------------------------
    // Cache isolation + invalidation
    // ---------------------------------------------------------------

    @Test
    void cacheIsPerUserAndInvalidatedOnRepublish() {
        service.publish(alice.getId());
        service.publish(bob.getId());

        assertEquals("Alice A", service.getPublic("alice", "203.0.113.8", null).profile().fullName());
        assertEquals("Bob B", service.getPublic("bob", "203.0.113.8", null).profile().fullName());
        // Second reads are cache hits: snapshot store consulted once per user.
        service.getPublic("alice", "203.0.113.9", null);
        service.getPublic("BOB", "203.0.113.9", null);
        verify(publicationRepository, times(2))
                .findFirstByPortfolioIdOrderByPublishedAtDesc(any());

        aliceProfile.setHeadline("New Headline");
        service.publish(alice.getId());
        assertEquals("New Headline",
                service.getPublic("alice", "203.0.113.10", null).profile().headline());
        assertEquals("Frontend Developer",
                service.getPublic("bob", "203.0.113.10", null).profile().headline(),
                "alice re-publish must not disturb bob's cache entry");
    }

    // ---------------------------------------------------------------
    // Analytics
    // ---------------------------------------------------------------

    @Test
    void pageViewRecordedOncePerIpPerMinuteWithoutRawIp() {
        service.publish(alice.getId());
        service.getPublic("alice", "203.0.113.20", "https://example.com/");
        service.getPublic("alice", "203.0.113.20", null);
        assertEquals(1, analytics.size(), "same IP within a minute is deduped");

        service.getPublic("alice", "203.0.113.21", null);
        assertEquals(2, analytics.size());
        AnalyticsEvent event = analytics.get(0);
        assertEquals(alice.getId(), event.getOwnerId());
        assertEquals("PAGE_VIEW", event.getEventType());
        assertEquals("/u/alice", event.getPageSlug());
        assertEquals(64, event.getIpHash().length(), "SHA-256 hex");
        assertFalse(event.getIpHash().contains("203.0.113"));
    }

    // ---------------------------------------------------------------
    // Sitemap
    // ---------------------------------------------------------------

    @Test
    void sitemapListsOnlyPublishedActiveUsers() {
        assertTrue(service.sitemapUsernames().isEmpty());
        service.publish(alice.getId());
        service.publish(bob.getId());
        bob.setStatus(UserStatus.SUSPENDED);

        var entries = service.sitemapUsernames();
        assertEquals(1, entries.size());
        assertEquals("alice", entries.get(0).username());
        assertNotNull(entries.get(0).updatedAt());

        service.unpublish(alice.getId());
        assertTrue(service.sitemapUsernames().isEmpty());
    }

    // ---------------------------------------------------------------
    // Contact + inbox
    // ---------------------------------------------------------------

    @Test
    void contactOnlyWhenPublishedAndLandsInOwnerInbox() {
        PublicContactRequest request = contactRequest();
        assertThrows(ResourceNotFoundException.class,
                () -> service.submitContact("alice", request, "203.0.113.30", "UA", null));
        assertThrows(ResourceNotFoundException.class,
                () -> service.submitContact("nobody", request, "203.0.113.30", "UA", null));
        assertTrue(inquiries.isEmpty());

        service.publish(alice.getId());
        var response = service.submitContact("ALICE", request, "203.0.113.30", "UA", null);
        assertEquals("NEW", response.status());
        assertEquals(1, inquiries.size());
        assertEquals(alice.getId(), inquiries.get(0).getOwnerId());

        var aliceInbox = service.listInbox(alice.getId(), null, 0, 20);
        assertEquals(1, aliceInbox.getTotalElements());
        assertEquals("Recruiter Rita", aliceInbox.getContent().get(0).name());
        assertEquals("Acme Labs", aliceInbox.getContent().get(0).company(),
                "optional company is stored and shown in the owner inbox");
        assertEquals("PORTFOLIO", aliceInbox.getContent().get(0).source(),
                "inbox DTO exposes source so the UI can label Portfolio contact vs Business enquiry");
        assertEquals(1, service.listInbox(alice.getId(), null, "portfolio", 0, 20).getTotalElements());
        assertEquals(0, service.listInbox(alice.getId(), null, "BUSINESS", 0, 20).getTotalElements());
        assertThrows(BadRequestException.class,
                () -> service.listInbox(alice.getId(), null, "OTHER", 0, 20));
        assertNull(inquiries.get(0).getIpAddress(),
                "privacy: client IP is not persisted on public inquiries");
        assertNull(inquiries.get(0).getUserAgent());
        assertNull(inquiries.get(0).getReferrer());
        assertEquals(0, service.listInbox(bob.getId(), null, 0, 20).getTotalElements(),
                "bob must not see alice's inbox");
    }

    @Test
    void inboxTriageAliasesAndCrossUserIsolation() {
        service.publish(alice.getId());
        var created = service.submitContact("alice", contactRequest(), "203.0.113.31", "UA", null);

        assertThrows(ResourceNotFoundException.class, () -> service.updateInboxItem(
                bob.getId(), created.id(), statusRequest("READ")));

        var read = service.updateInboxItem(alice.getId(), created.id(), statusRequest("READ"));
        assertEquals("CONTACTED", read.status());
        var replied = service.updateInboxItem(alice.getId(), created.id(), statusRequest("REPLIED"));
        assertEquals("CONTACTED", replied.status());
        var archived = service.updateInboxItem(alice.getId(), created.id(), statusRequest("ARCHIVED"));
        assertEquals("COMPLETED", archived.status());
        var interview = service.updateInboxItem(alice.getId(), created.id(), statusRequest("INTERVIEW"));
        assertEquals("INTERVIEW", interview.status());

        assertThrows(BadRequestException.class, () -> service.updateInboxItem(
                alice.getId(), created.id(), statusRequest("MAYBE")));
    }

    @Test
    void inboxDeleteIsOwnerScopedSoftDelete() {
        service.publish(alice.getId());
        var created = service.submitContact("alice", contactRequest(), "203.0.113.33", "UA", null);
        assertThrows(ResourceNotFoundException.class,
                () -> service.deleteInboxItem(bob.getId(), created.id()),
                "cross-user delete must 404");
        service.deleteInboxItem(alice.getId(), created.id());
        assertEquals(0, service.listInbox(alice.getId(), null, 0, 20).getTotalElements(),
                "deleted message leaves the inbox");
        assertThrows(ResourceNotFoundException.class,
                () -> service.deleteInboxItem(alice.getId(), created.id()),
                "deleting twice must 404");
    }

    @Test
    void contactValidationRunsAfterPublishedCheck() {
        PublicContactRequest bad = contactRequest();
        bad.setEmail("not-an-email");
        // Unpublished: 404 wins over validation.
        assertThrows(ResourceNotFoundException.class,
                () -> service.submitContact("alice", bad, "203.0.113.32", "UA", null));
        service.publish(alice.getId());
        assertThrows(BadRequestException.class,
                () -> service.submitContact("alice", bad, "203.0.113.32", "UA", null));
        assertTrue(inquiries.isEmpty());
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    private User addUser(String username, String email) {
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash("hash");
        user.setStatus(UserStatus.ACTIVE);
        users.put(user.getId(), user);
        return user;
    }

    private Profile addProfile(User owner, String fullName, String headline) {
        Profile profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(owner.getId());
        profile.setFullName(fullName);
        profile.setHeadline(headline);
        profile.setBio("");
        profiles.put(owner.getId(), profile);
        return profile;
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

    private PublicContactRequest contactRequest() {
        PublicContactRequest request = new PublicContactRequest();
        request.setName("Recruiter Rita");
        request.setEmail("rita@example.com");
        request.setCompany("Acme Labs");
        request.setSubject("Backend role");
        request.setMessage("Hello, we would like to talk about a backend role.");
        return request;
    }

    private InboxStatusUpdateRequest statusRequest(String status) {
        InboxStatusUpdateRequest request = new InboxStatusUpdateRequest();
        request.setStatus(status);
        return request;
    }

    private PageImpl<ContactInquiry> inboxPage(UUID ownerId, Object status, Pageable pageable) {
        return inboxPage(ownerId, status, null, pageable);
    }

    private PageImpl<ContactInquiry> inboxPage(UUID ownerId, Object status, String source, Pageable pageable) {
        List<ContactInquiry> mine = inquiries.stream()
                .filter(i -> i.getOwnerId().equals(ownerId))
                .filter(i -> i.getDeletedAt() == null)
                .filter(i -> status == null || i.getStatus() == status)
                .filter(i -> source == null || source.equals(i.getSource()))
                .sorted(Comparator.comparing(ContactInquiry::getCreatedAt).reversed())
                .toList();
        return new PageImpl<>(mine, pageable, mine.size());
    }
}
