package com.raviranjan.os.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.raviranjan.os.domain.entity.Article;
import com.raviranjan.os.domain.entity.ArticleTag;
import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.ResumePreference;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ArticleStatus;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.repository.AchievementRepository;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.CertificationRepository;
import com.raviranjan.os.repository.ContributionStoryRepository;
import com.raviranjan.os.repository.DsaNoteRepository;
import com.raviranjan.os.repository.DsaProblemRepository;
import com.raviranjan.os.repository.EducationRepository;
import com.raviranjan.os.repository.ExperienceRepository;
import com.raviranjan.os.repository.HomepageSectionRepository;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.repository.LabExperimentRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.ResearchRepository;
import com.raviranjan.os.repository.ResumePreferenceRepository;
import com.raviranjan.os.repository.SiteSettingRepository;
import com.raviranjan.os.repository.SkillRepository;
import com.raviranjan.os.repository.SocialLinkRepository;
import com.raviranjan.os.service.PortfolioScopeService;
import com.raviranjan.os.service.PortfolioSnapshotBuilder;
import com.raviranjan.os.service.ResumePreferenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Phase 8A snapshot gap: publish/preview payloads carry the portfolio's
 * saved {@code resumePreferences} (template/order/hidden, defaults when
 * unset, never another portfolio's) and each published article's
 * {@code tags}, so the public resume honours the saved layout and the
 * writing cards show tags. Pre-Phase-8A snapshots still deserialize
 * (null preferences = classic default, empty tags).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PortfolioSnapshotPhase8ATest {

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
    @Mock HomepageSectionRepository homepageSectionRepository;
    @Mock SiteSettingRepository siteSettingRepository;
    @Mock ResumePreferenceRepository resumePreferenceRepository;
    @Mock PortfolioScopeService scopeService;

    PortfolioSnapshotBuilder builder;
    User alice;
    Profile profile;
    UUID defaultPortfolioId;
    UUID secondPortfolioId;
    final Map<String, ResumePreference> preferences = new HashMap<>();

    @BeforeEach
    void setUp() {
        builder = new PortfolioSnapshotBuilder(projectRepository, experienceRepository,
                educationRepository, skillRepository, achievementRepository,
                certificationRepository, socialLinkRepository, articleRepository,
                labRepository, researchRepository, dsaProblemRepository,
                dsaNoteRepository, storyRepository, integrationRepository,
                homepageSectionRepository, siteSettingRepository, null, null,
                new ResumePreferenceService(resumePreferenceRepository, scopeService));
        alice = new User();
        alice.setId(UUID.randomUUID());
        alice.setUsername("alice");
        alice.setEmail("alice@example.com");
        profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(alice.getId());
        profile.setFullName("Alice A");
        profile.setHeadline("Developer");
        defaultPortfolioId = UUID.randomUUID();
        secondPortfolioId = UUID.randomUUID();
        Portfolio def = new Portfolio();
        def.setId(defaultPortfolioId);
        def.setOwnerId(alice.getId());
        def.setDefault(true);
        when(scopeService.defaultPortfolio(alice.getId())).thenReturn(def);
        when(resumePreferenceRepository.findByOwnerIdAndPortfolioId(any(), any()))
                .thenAnswer(inv -> Optional.ofNullable(
                        preferences.get(inv.getArgument(0) + "|" + inv.getArgument(1))));
        when(resumePreferenceRepository.findByOwnerIdAndPortfolioIdIsNull(any()))
                .thenAnswer(inv -> Optional.ofNullable(
                        preferences.get(inv.getArgument(0) + "|null")));
    }

    private void savePreference(UUID portfolioId, String template,
                                String order, String hidden) {
        ResumePreference row = new ResumePreference();
        row.setId(UUID.randomUUID());
        row.setOwnerId(alice.getId());
        row.setPortfolioId(portfolioId);
        row.setTemplate(template);
        row.setSectionOrder(order);
        row.setHiddenSections(hidden);
        preferences.put(alice.getId() + "|" + portfolioId, row);
    }

    private PublicPortfolioDto build(UUID portfolioId, boolean isDefault, Instant publishedAt) {
        return builder.build(alice, profile, "showcase-default", Map.of(), publishedAt,
                isDefault ? "main" : "design", isDefault ? "Main" : "Design",
                portfolioId, isDefault);
    }

    @Test
    void snapshotAndPreviewCarrySavedResumePreferences() {
        savePreference(defaultPortfolioId, "modern",
                "experience,skills,summary,projects,education,credentials",
                "credentials,summary");

        for (Instant publishedAt : new Instant[]{Instant.now(), null}) {
            // Publish snapshot and owner preview share this payload.
            PublicPortfolioDto payload = build(defaultPortfolioId, true, publishedAt);
            assertNotNull(payload.resumePreferences());
            assertEquals("modern", payload.resumePreferences().template());
            assertEquals(List.of("experience", "skills", "summary", "projects",
                    "education", "credentials"),
                    payload.resumePreferences().sectionOrder());
            // Hidden normalized to canonical section order.
            assertEquals(List.of("summary", "credentials"),
                    payload.resumePreferences().hiddenSections());
        }
    }

    @Test
    void defaultsWhenUnsetAndNoCrossPortfolioInheritance() {
        PublicPortfolioDto unset = build(defaultPortfolioId, true, Instant.now());
        assertEquals("classic", unset.resumePreferences().template());
        assertEquals(ResumePreferenceService.SECTIONS,
                unset.resumePreferences().sectionOrder());
        assertEquals(List.of(), unset.resumePreferences().hiddenSections());

        // Default portfolio's layout must not leak into another portfolio.
        savePreference(defaultPortfolioId, "minimal",
                "skills,summary,experience,projects,education,credentials", "projects");
        PublicPortfolioDto second = build(secondPortfolioId, false, Instant.now());
        assertEquals("classic", second.resumePreferences().template());
        assertEquals(List.of(), second.resumePreferences().hiddenSections());

        // The second portfolio's own saved layout is captured for it.
        savePreference(secondPortfolioId, "modern",
                "projects,experience,summary,skills,education,credentials", "skills");
        PublicPortfolioDto secondSaved = build(secondPortfolioId, false, Instant.now());
        assertEquals("modern", secondSaved.resumePreferences().template());
        assertEquals("projects", secondSaved.resumePreferences().sectionOrder().get(0));
        assertEquals(List.of("skills"), secondSaved.resumePreferences().hiddenSections());
        // ...and the default portfolio still gets its own.
        assertEquals("minimal",
                build(defaultPortfolioId, true, Instant.now()).resumePreferences().template());
    }

    @Test
    void legacyNullPortfolioPreferenceAppliesToDefaultOnly() {
        savePreference(null, "minimal",
                "skills,summary,experience,projects,education,credentials", "");
        assertEquals("minimal",
                build(defaultPortfolioId, true, Instant.now()).resumePreferences().template());
        assertEquals("classic",
                build(secondPortfolioId, false, Instant.now()).resumePreferences().template());
    }

    @Test
    void snapshotArticlesCarrySortedTags() throws Exception {
        Article tagged = article("hello", defaultPortfolioId);
        tagged.setTags(Set.of(tag("Spring Boot"), tag("java"), tag("APIs")));
        Article untagged = article("plain", defaultPortfolioId);
        untagged.setTags(Set.of());
        when(articleRepository
                .findByOwnerIdAndStatusAndDeletedAtIsNullOrderByPublishedAtDescCreatedAtDesc(
                        alice.getId(), ArticleStatus.PUBLISHED))
                .thenReturn(List.of(tagged, untagged));

        PublicPortfolioDto payload = build(defaultPortfolioId, true, Instant.now());

        assertEquals(2, payload.articles().size());
        assertEquals(List.of("APIs", "java", "Spring Boot"),
                payload.articles().get(0).tags());
        assertEquals(List.of(), payload.articles().get(1).tags());

        String json = new ObjectMapper().registerModule(new JavaTimeModule())
                .writeValueAsString(payload);
        assertTrue(json.contains("\"resumePreferences\""));
        assertTrue(json.contains("\"tags\":[\"APIs\",\"java\",\"Spring Boot\"]"));
    }

    @Test
    void prePhase8ASnapshotDeserializesWithNullPreferencesAndEmptyTags() throws Exception {
        String oldJson = """
                {"username":"alice","templateKey":"showcase-default",
                 "publishedAt":null,
                 "profile":{"fullName":"Alice A","headline":"Dev","bio":null,
                   "avatarUrl":null,"location":null,"email":null,
                   "availableForHire":false,"resumeUrl":null},
                 "projects":[],"experiences":[],"education":[],"skills":[],
                 "achievements":[],"certifications":[],"socialLinks":[],
                 "articles":[{"slug":"hello","title":"Hello","summary":null,
                   "content":"body","coverImageUrl":null,"publishedAt":null,
                   "readingTimeMinutes":3}]}
                """;
        PublicPortfolioDto payload = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .readValue(oldJson, PublicPortfolioDto.class);
        assertNull(payload.resumePreferences(),
                "old snapshots have no preferences; clients use classic defaults");
        assertEquals(1, payload.articles().size());
        assertEquals(List.of(), payload.articles().get(0).tags());
    }

    private Article article(String slug, UUID portfolioId) {
        Article article = new Article();
        article.setId(UUID.randomUUID());
        article.setOwnerId(alice.getId());
        article.setPortfolioId(portfolioId);
        article.setSlug(slug);
        article.setTitle(slug);
        article.setContent("body");
        article.setStatus(ArticleStatus.PUBLISHED);
        article.setPublishedAt(Instant.now());
        article.setReadingTimeMinutes(3);
        return article;
    }

    private ArticleTag tag(String name) {
        ArticleTag tag = new ArticleTag();
        tag.setId(UUID.randomUUID());
        tag.setName(name);
        tag.setSlug(name.toLowerCase().replace(' ', '-'));
        return tag;
    }
}
