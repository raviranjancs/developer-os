package com.raviranjan.os.portfolio;

import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.SiteSetting;
import com.raviranjan.os.domain.entity.User;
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
import com.raviranjan.os.repository.SiteSettingRepository;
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
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * Phase 17 auto-generated resume: legacy resume-builder header overrides
 * (resumeFullName/resumeHeadline/resumeSummary site settings) are captured
 * into the published snapshot, owner-scoped; blank/absent overrides yield
 * a null resume block so the sheet falls back to profile fields.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PortfolioSnapshotPhase17ResumeTest {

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

    PortfolioSnapshotBuilder builder;
    User alice;
    Profile profile;

    @BeforeEach
    void setUp() {
        builder = new PortfolioSnapshotBuilder(projectRepository, experienceRepository,
                educationRepository, skillRepository, achievementRepository,
                certificationRepository, socialLinkRepository, articleRepository,
                labRepository, researchRepository, dsaProblemRepository,
                dsaNoteRepository, storyRepository, integrationRepository,
                homepageSectionRepository, siteSettingRepository);
        alice = new User();
        alice.setId(UUID.randomUUID());
        alice.setUsername("alice");
        alice.setEmail("alice@example.com");
        profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(alice.getId());
        profile.setFullName("Alice A");
        profile.setHeadline("Developer");
        profile.setBio("Bio text");
    }

    private SiteSetting setting(String key, String value) {
        SiteSetting setting = new SiteSetting();
        setting.setOwnerId(alice.getId());
        setting.setSettingKey(key + "#" + alice.getId());
        setting.setSettingValue(value);
        return setting;
    }

    @Test
    void snapshotCapturesResumeOverridesFromOwnSettings() {
        when(siteSettingRepository.findByOwnerId(alice.getId())).thenReturn(List.of(
                setting("resumeFullName", "Alice Anderson"),
                setting("resumeHeadline", "Backend Developer"),
                setting("resumeSummary", "Executive summary"),
                setting("theme", "dark")));

        PublicPortfolioDto snapshot =
                builder.build(alice, profile, "showcase-default", Instant.now());

        assertNotNull(snapshot.resume());
        assertEquals("Alice Anderson", snapshot.resume().fullName());
        assertEquals("Backend Developer", snapshot.resume().headline());
        assertEquals("Executive summary", snapshot.resume().summary());
    }

    @Test
    void resumeEmailAbsentByDefault() {
        when(siteSettingRepository.findByOwnerId(alice.getId())).thenReturn(List.of(
                setting("resumeFullName", "Alice Anderson")));
        PublicPortfolioDto snapshot =
                builder.build(alice, profile, "showcase-default", Instant.now());
        assertNotNull(snapshot.resume());
        assertNull(snapshot.resume().email());
    }

    @Test
    void resumeEmailCapturedOnlyOnOptIn() {
        when(siteSettingRepository.findByOwnerId(alice.getId())).thenReturn(List.of(
                setting("resumeShowEmail", "true")));
        PublicPortfolioDto snapshot =
                builder.build(alice, profile, "showcase-default", Instant.now());
        assertNotNull(snapshot.resume());
        assertEquals("alice@example.com", snapshot.resume().email());
    }

    @Test
    void blankOrAbsentOverridesYieldNullResumeBlock() {
        when(siteSettingRepository.findByOwnerId(alice.getId())).thenReturn(List.of(
                setting("resumeFullName", "  "),
                setting("resumeSummary", "")));

        PublicPortfolioDto snapshot =
                builder.build(alice, profile, "showcase-default", Instant.now());

        assertNull(snapshot.resume());
    }
}
