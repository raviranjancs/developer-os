package com.raviranjan.os.portfolio;

import com.raviranjan.os.domain.entity.Experience;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.repository.*;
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
import static org.mockito.Mockito.when;

/**
 * Phase 18 oneaios parity: internship entries keep their employment type
 * and offer-letter / completion-certificate verification links in the
 * published snapshot so the public Internships panel can render them.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PortfolioSnapshotPhase18ExperienceTest {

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
    }

    @Test
    void snapshotCarriesInternshipTypeAndVerificationLinks() {
        Experience internship = new Experience();
        internship.setOwnerId(alice.getId());
        internship.setCompany("Acme Labs");
        internship.setRole("Backend Intern");
        internship.setEmploymentType("Internship");
        internship.setStartDate(LocalDate.of(2025, 1, 1));
        internship.setOfferLetterUrl("https://example.com/offer.pdf");
        internship.setCertificateUrl("https://example.com/certificate.pdf");
        when(experienceRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(alice.getId()))
                .thenReturn(List.of(internship));

        PublicPortfolioDto snapshot =
                builder.build(alice, profile, "showcase-default", Instant.now());

        assertEquals(1, snapshot.experiences().size());
        var entry = snapshot.experiences().get(0);
        assertEquals("Internship", entry.employmentType());
        assertEquals("https://example.com/offer.pdf", entry.offerLetterUrl());
        assertEquals("https://example.com/certificate.pdf", entry.certificateUrl());
    }
}
