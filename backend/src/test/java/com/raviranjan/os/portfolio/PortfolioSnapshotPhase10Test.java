package com.raviranjan.os.portfolio;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.raviranjan.os.domain.entity.Article;
import com.raviranjan.os.domain.entity.ContributionStory;
import com.raviranjan.os.domain.entity.DsaNote;
import com.raviranjan.os.domain.entity.DsaProblem;
import com.raviranjan.os.domain.entity.IntegrationAccount;
import com.raviranjan.os.domain.entity.LabExperiment;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Research;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ArticleStatus;
import com.raviranjan.os.domain.enums.LabStatus;
import com.raviranjan.os.domain.enums.ProviderType;
import com.raviranjan.os.domain.enums.ResearchStatus;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.repository.AchievementRepository;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.CertificationRepository;
import com.raviranjan.os.repository.ContributionStoryRepository;
import com.raviranjan.os.repository.DsaNoteRepository;
import com.raviranjan.os.repository.DsaProblemRepository;
import com.raviranjan.os.repository.EducationRepository;
import com.raviranjan.os.repository.ExperienceRepository;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.repository.LabExperimentRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.ResearchRepository;
import com.raviranjan.os.repository.SkillRepository;
import com.raviranjan.os.repository.SocialLinkRepository;
import com.raviranjan.os.service.PortfolioSnapshotBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/**
 * Phase 10 public snapshot modules: visibility filters (published
 * articles, non-shelved lab, non-archived research), DSA notes nested
 * without solutionCode, enabled integrations with derived profile URLs
 * and no credentials, and pre-Phase-10 snapshot compatibility.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PortfolioSnapshotPhase10Test {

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

    PortfolioSnapshotBuilder builder;
    User alice;
    Profile profile;

    @BeforeEach
    void setUp() {
        builder = new PortfolioSnapshotBuilder(projectRepository, experienceRepository,
                educationRepository, skillRepository, achievementRepository,
                certificationRepository, socialLinkRepository, articleRepository,
                labRepository, researchRepository, dsaProblemRepository,
                dsaNoteRepository, storyRepository, integrationRepository);
        alice = new User();
        alice.setId(UUID.randomUUID());
        alice.setUsername("alice");
        alice.setEmail("alice@example.com");
        profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(alice.getId());
        profile.setFullName("Alice A");
    }

    @Test
    void snapshotIncludesModulesWithVisibilityFilters() {
        Article published = new Article();
        published.setSlug("hello");
        published.setTitle("Hello");
        published.setContent("body");
        published.setStatus(ArticleStatus.PUBLISHED);
        published.setPublishedAt(Instant.now());
        published.setReadingTimeMinutes(3);
        // The repository query itself enforces PUBLISHED + not-deleted;
        // verify the builder asks for exactly that.
        when(articleRepository
                .findByOwnerIdAndStatusAndDeletedAtIsNullOrderByPublishedAtDescCreatedAtDesc(
                        alice.getId(), ArticleStatus.PUBLISHED))
                .thenReturn(List.of(published));

        LabExperiment lab = new LabExperiment();
        lab.setSlug("cache-lab");
        lab.setTitle("Cache Lab");
        lab.setStatus(LabStatus.ACTIVE);
        lab.setProgress(40);
        when(labRepository.findByOwnerIdAndStatusInOrderByCreatedAtDesc(eq(alice.getId()),
                argThat(statuses -> statuses.contains(LabStatus.ACTIVE)
                        && statuses.contains(LabStatus.COMPLETED)
                        && !statuses.contains(LabStatus.SHELVED))))
                .thenReturn(List.of(lab));

        Research research = new Research();
        research.setSlug("paper");
        research.setTitle("Paper");
        research.setAbstractText("abs");
        research.setAuthors("Alice");
        research.setStatus(ResearchStatus.SUBMITTED);
        when(researchRepository.findByOwnerIdAndStatusInOrderByCreatedAtDesc(eq(alice.getId()),
                argThat(statuses -> !statuses.contains(ResearchStatus.ARCHIVED)
                        && statuses.contains(ResearchStatus.PUBLISHED))))
                .thenReturn(List.of(research));

        DsaProblem problem = new DsaProblem();
        problem.setId(UUID.randomUUID());
        problem.setPlatform("LEETCODE");
        problem.setTitle("Two Sum");
        problem.setSlug("two-sum");
        problem.setDifficulty("EASY");
        DsaNote note = new DsaNote();
        note.setProblem(problem);
        note.setPattern("Hash map");
        note.setTimeComplexity("O(n)");
        note.setSpaceComplexity("O(n)");
        note.setSolutionCode("SECRET_SOLUTION");
        note.setExplanation("One pass with a map");
        when(dsaProblemRepository.findByOwnerIdOrderByCreatedAtDesc(alice.getId()))
                .thenReturn(List.of(problem));
        when(dsaNoteRepository.findByOwnerIdOrderByCreatedAtAsc(alice.getId()))
                .thenReturn(List.of(note));

        ContributionStory story = new ContributionStory();
        story.setRepository("owner/repo");
        story.setTitle("Fix bug");
        story.setWhatIContributed("patch");
        story.setProblem("crash");
        story.setContributionDate(LocalDate.of(2026, 1, 2));
        when(storyRepository.findByOwnerIdOrderByContributionDateDescCreatedAtDesc(alice.getId()))
                .thenReturn(List.of(story));

        IntegrationAccount github = integration(ProviderType.GITHUB, "alice-dev", true);
        github.setCredentialsEncrypted("SECRET_CREDENTIAL");
        IntegrationAccount gfg = integration(ProviderType.GFG, "alice_gfg", true);
        when(integrationRepository.findByOwnerIdAndEnabledTrueOrderByProviderAsc(alice.getId()))
                .thenReturn(List.of(github, gfg));

        PublicPortfolioDto payload = builder.build(alice, profile, "showcase-default",
                Instant.now());

        assertEquals(1, payload.articles().size());
        assertEquals("hello", payload.articles().get(0).slug());
        assertEquals(1, payload.labExperiments().size());
        assertEquals("ACTIVE", payload.labExperiments().get(0).status());
        assertEquals(1, payload.research().size());
        assertEquals("SUBMITTED", payload.research().get(0).status());
        assertEquals(1, payload.dsaProblems().size());
        assertEquals(1, payload.dsaProblems().get(0).notes().size());
        assertEquals("One pass with a map",
                payload.dsaProblems().get(0).notes().get(0).explanation());
        assertEquals(1, payload.stories().size());
        assertEquals(2, payload.integrations().size());
        assertEquals("https://github.com/alice-dev",
                payload.integrations().get(0).profileUrl());
        assertEquals("https://www.geeksforgeeks.org/user/alice_gfg",
                payload.integrations().get(1).profileUrl());
    }

    @Test
    void serializedSnapshotNeverContainsSolutionCodeOrCredentials() throws Exception {
        DsaProblem problem = new DsaProblem();
        problem.setId(UUID.randomUUID());
        problem.setPlatform("LEETCODE");
        problem.setTitle("Two Sum");
        problem.setSlug("two-sum");
        problem.setDifficulty("EASY");
        DsaNote note = new DsaNote();
        note.setProblem(problem);
        note.setSolutionCode("SECRET_SOLUTION");
        note.setExplanation("explained");
        when(dsaProblemRepository.findByOwnerIdOrderByCreatedAtDesc(alice.getId()))
                .thenReturn(List.of(problem));
        when(dsaNoteRepository.findByOwnerIdOrderByCreatedAtAsc(alice.getId()))
                .thenReturn(List.of(note));
        IntegrationAccount github = integration(ProviderType.GITHUB, "alice-dev", true);
        github.setCredentialsEncrypted("SECRET_CREDENTIAL");
        when(integrationRepository.findByOwnerIdAndEnabledTrueOrderByProviderAsc(alice.getId()))
                .thenReturn(List.of(github));

        PublicPortfolioDto payload = builder.build(alice, profile, "showcase-default",
                Instant.now());
        String json = new ObjectMapper().registerModule(new JavaTimeModule())
                .writeValueAsString(payload);
        assertFalse(json.contains("SECRET_SOLUTION"), "solutionCode must stay private");
        assertFalse(json.contains("SECRET_CREDENTIAL"), "credentials must stay private");
        assertFalse(json.contains("solutionCode"));
        assertFalse(json.contains("credentialsEncrypted"));
    }

    @Test
    void prePhase10SnapshotDeserializesWithEmptyModuleLists() throws Exception {
        String oldJson = """
                {"username":"alice","templateKey":"showcase-default",
                 "publishedAt":null,
                 "profile":{"fullName":"Alice A","headline":"Dev","bio":null,
                   "avatarUrl":null,"location":null,"email":null,
                   "availableForHire":false,"resumeUrl":null},
                 "projects":[],"experiences":[],"education":[],"skills":[],
                 "achievements":[],"certifications":[],"socialLinks":[]}
                """;
        PublicPortfolioDto payload = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .readValue(oldJson, PublicPortfolioDto.class);
        assertNotNull(payload.themeOptions());
        assertTrue(payload.articles().isEmpty());
        assertTrue(payload.labExperiments().isEmpty());
        assertTrue(payload.research().isEmpty());
        assertTrue(payload.dsaProblems().isEmpty());
        assertTrue(payload.stories().isEmpty());
        assertTrue(payload.integrations().isEmpty());
    }

    private IntegrationAccount integration(ProviderType provider, String id, boolean enabled) {
        IntegrationAccount account = new IntegrationAccount();
        account.setId(UUID.randomUUID());
        account.setOwnerId(alice.getId());
        account.setProvider(provider);
        account.setAccountIdentifier(id);
        account.setEnabled(enabled);
        return account;
    }
}
