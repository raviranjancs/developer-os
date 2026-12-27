package com.raviranjan.os.me;

import com.raviranjan.os.domain.entity.Experience;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Role;
import com.raviranjan.os.domain.entity.Skill;
import com.raviranjan.os.domain.entity.SkillCategory;
import com.raviranjan.os.domain.entity.SocialLink;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.dto.me.MeAccountDto;
import com.raviranjan.os.dto.me.MeAccountUpdateRequest;
import com.raviranjan.os.dto.me.MeExperienceDto;
import com.raviranjan.os.dto.me.MeSkillDto;
import com.raviranjan.os.dto.me.MeSocialLinkDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AchievementRepository;
import com.raviranjan.os.repository.CertificationRepository;
import com.raviranjan.os.repository.EducationRepository;
import com.raviranjan.os.repository.ExperienceRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.SkillCategoryRepository;
import com.raviranjan.os.repository.SkillRepository;
import com.raviranjan.os.repository.SocialLinkRepository;
import com.raviranjan.os.repository.UserRepository;
import com.raviranjan.os.service.MeContentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Phase 3 owner-scoped CRUD: isolation (cross-user = 404), creation
 * ownership/defaults, account summary counts + completion, PATCH
 * displayName. Service-level Mockito style, like SessionAndIsolationTest.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MeContentServiceTest {

    @Mock UserRepository userRepository;
    @Mock ProfileRepository profileRepository;
    @Mock ProjectRepository projectRepository;
    @Mock ExperienceRepository experienceRepository;
    @Mock EducationRepository educationRepository;
    @Mock SkillRepository skillRepository;
    @Mock SkillCategoryRepository skillCategoryRepository;
    @Mock AchievementRepository achievementRepository;
    @Mock CertificationRepository certificationRepository;
    @Mock SocialLinkRepository socialLinkRepository;

    MeContentService service;
    User alice;
    UUID bobId;

    @BeforeEach
    void setUp() {
        service = new MeContentService(userRepository, profileRepository, projectRepository,
                experienceRepository, educationRepository, skillRepository,
                skillCategoryRepository, achievementRepository, certificationRepository,
                socialLinkRepository);
        alice = new User();
        alice.setId(UUID.randomUUID());
        alice.setUsername("alice");
        alice.setEmail("alice@example.com");
        alice.setDisplayName("Alice A");
        alice.setPasswordHash("hash");
        bobId = UUID.randomUUID();
    }

    // ---------------------------------------------------------------
    // Isolation: Bob cannot read / update / delete Alice's rows.
    // Owner-scoped queries find nothing for Bob: 404, not 403.
    // ---------------------------------------------------------------

    @Test
    void userCannotReadUpdateOrDeleteAnotherUsersExperience() {
        UUID id = UUID.randomUUID();
        when(experienceRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getExperience(bobId, id));
        assertThrows(ResourceNotFoundException.class,
                () -> service.updateExperience(bobId, id, experienceDto()));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteExperience(bobId, id));
        verify(experienceRepository, never()).save(any());
        verify(experienceRepository, never()).delete(any());
    }

    @Test
    void userCannotReadUpdateOrDeleteAnotherUsersSkill() {
        UUID id = UUID.randomUUID();
        when(skillRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getSkill(bobId, id));
        assertThrows(ResourceNotFoundException.class, () -> service.updateSkill(bobId, id, skillDto()));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteSkill(bobId, id));
        verify(skillRepository, never()).save(any());
        verify(skillRepository, never()).delete(any());
    }

    @Test
    void userCannotReadUpdateOrDeleteAnotherUsersSocialLink() {
        UUID id = UUID.randomUUID();
        Profile bobProfile = new Profile();
        bobProfile.setId(UUID.randomUUID());
        bobProfile.setOwnerId(bobId);
        when(profileRepository.findByOwnerId(bobId)).thenReturn(Optional.of(bobProfile));
        // Alice's link id does not exist under Bob's profile.
        when(socialLinkRepository.findByIdAndProfileId(id, bobProfile.getId()))
                .thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getSocialLink(bobId, id));
        assertThrows(ResourceNotFoundException.class,
                () -> service.updateSocialLink(bobId, id, socialLinkDto()));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteSocialLink(bobId, id));
        verify(socialLinkRepository, never()).save(any());
        verify(socialLinkRepository, never()).delete(any());
    }

    @Test
    void userCannotReadUpdateOrDeleteAnotherUsersEducationAchievementCertification() {
        UUID id = UUID.randomUUID();
        when(educationRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());
        when(achievementRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());
        when(certificationRepository.findByIdAndOwnerId(id, bobId)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getEducation(bobId, id));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteEducation(bobId, id));
        assertThrows(ResourceNotFoundException.class, () -> service.getAchievement(bobId, id));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteAchievement(bobId, id));
        assertThrows(ResourceNotFoundException.class, () -> service.getCertification(bobId, id));
        assertThrows(ResourceNotFoundException.class, () -> service.deleteCertification(bobId, id));
    }

    // ---------------------------------------------------------------
    // Creation: owner from principal, defaults, validation
    // ---------------------------------------------------------------

    @Test
    void createdExperienceIsOwnedAndCurrentClearsEndDate() {
        when(experienceRepository.save(any(Experience.class))).thenAnswer(inv -> {
            Experience e = inv.getArgument(0);
            e.setId(UUID.randomUUID());
            return e;
        });
        MeExperienceDto dto = experienceDto();
        dto.setCurrent(true);
        dto.setEndDate(LocalDate.of(2024, 1, 1));
        MeExperienceDto created = service.createExperience(alice.getId(), dto);
        assertNull(created.getEndDate(), "current role must not keep an end date");
        assertEquals("FULL_TIME", created.getEmploymentType());
        ArgumentCaptor<Experience> captor = ArgumentCaptor.forClass(Experience.class);
        verify(experienceRepository).save(captor.capture());
        assertEquals(alice.getId(), captor.getValue().getOwnerId());
    }

    @Test
    void experienceEndBeforeStartIsRejected() {
        MeExperienceDto dto = experienceDto();
        dto.setStartDate(LocalDate.of(2024, 6, 1));
        dto.setEndDate(LocalDate.of(2024, 1, 1));
        assertThrows(BadRequestException.class, () -> service.createExperience(alice.getId(), dto));
        verify(experienceRepository, never()).save(any());
    }

    @Test
    void createdSkillFindOrCreatesOwnedCategoryAndRejectsDuplicateName() {
        when(skillRepository.findByOwnerIdAndNameIgnoreCase(alice.getId(), "Java"))
                .thenReturn(Optional.empty());
        when(skillCategoryRepository.findByOwnerIdAndNameIgnoreCase(alice.getId(), "Languages"))
                .thenReturn(Optional.empty());
        when(skillCategoryRepository.existsBySlug("languages")).thenReturn(true); // legacy slug taken
        when(skillCategoryRepository.save(any(SkillCategory.class))).thenAnswer(inv -> {
            SkillCategory c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });
        when(skillRepository.save(any(Skill.class))).thenAnswer(inv -> {
            Skill s = inv.getArgument(0);
            s.setId(UUID.randomUUID());
            return s;
        });

        MeSkillDto created = service.createSkill(alice.getId(), skillDto());
        assertEquals("Languages", created.getCategory());
        assertNotNull(created.getCategoryId());

        ArgumentCaptor<Skill> skillCaptor = ArgumentCaptor.forClass(Skill.class);
        verify(skillRepository).save(skillCaptor.capture());
        assertEquals(alice.getId(), skillCaptor.getValue().getOwnerId());
        ArgumentCaptor<SkillCategory> catCaptor = ArgumentCaptor.forClass(SkillCategory.class);
        verify(skillCategoryRepository).save(catCaptor.capture());
        assertEquals(alice.getId(), catCaptor.getValue().getOwnerId());
        assertTrue(catCaptor.getValue().getSlug().startsWith("languages-"),
                "slug must be suffixed when the plain slug is taken");

        // Same name again for the same owner -> 400 (another owner may reuse it).
        Skill existing = new Skill();
        existing.setId(UUID.randomUUID());
        existing.setOwnerId(alice.getId());
        existing.setName("Java");
        when(skillRepository.findByOwnerIdAndNameIgnoreCase(alice.getId(), "Java"))
                .thenReturn(Optional.of(existing));
        assertThrows(BadRequestException.class, () -> service.createSkill(alice.getId(), skillDto()));
    }

    @Test
    void createdSocialLinkCreatesOwnProfileOnDemand() {
        when(profileRepository.findByOwnerId(alice.getId())).thenReturn(Optional.empty());
        when(userRepository.findById(alice.getId())).thenReturn(Optional.of(alice));
        when(profileRepository.save(any(Profile.class))).thenAnswer(inv -> {
            Profile p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        when(socialLinkRepository.save(any(SocialLink.class))).thenAnswer(inv -> {
            SocialLink l = inv.getArgument(0);
            l.setId(UUID.randomUUID());
            return l;
        });

        MeSocialLinkDto created = service.createSocialLink(alice.getId(), socialLinkDto());
        assertEquals("GitHub", created.getPlatform());
        assertTrue(created.getVisible());
        ArgumentCaptor<Profile> profileCaptor = ArgumentCaptor.forClass(Profile.class);
        verify(profileRepository).save(profileCaptor.capture());
        assertEquals(alice.getId(), profileCaptor.getValue().getOwnerId());
        ArgumentCaptor<SocialLink> linkCaptor = ArgumentCaptor.forClass(SocialLink.class);
        verify(socialLinkRepository).save(linkCaptor.capture());
        assertSame(profileCaptor.getValue(), linkCaptor.getValue().getProfile());
    }

    // ---------------------------------------------------------------
    // Account summary + PATCH displayName
    // ---------------------------------------------------------------

    @Test
    void accountSummaryCountsAndCompletion() {
        alice.setEmailVerifiedAt(Instant.now());
        Role role = new Role();
        role.setName("ROLE_USER");
        alice.setRoles(Set.of(role));
        when(userRepository.findById(alice.getId())).thenReturn(Optional.of(alice));

        Profile profile = new Profile();
        profile.setId(UUID.randomUUID());
        profile.setOwnerId(alice.getId());
        profile.setFullName("Alice A");        // +10
        profile.setHeadline("Backend dev");    // +15
        profile.setBio("");                    // +0
        profile.setAvatarUrl("https://example.com/a.png"); // +5
        // location / currentFocus / resumeUrl blank: +0
        when(profileRepository.findByOwnerId(alice.getId())).thenReturn(Optional.of(profile));

        when(projectRepository.countByOwnerIdAndDeletedAtIsNull(alice.getId())).thenReturn(2L); // +15
        when(experienceRepository.countByOwnerId(alice.getId())).thenReturn(1L);                // +10
        when(educationRepository.countByOwnerId(alice.getId())).thenReturn(1L);
        when(skillRepository.countByOwnerId(alice.getId())).thenReturn(3L);                     // +15
        when(achievementRepository.countByOwnerId(alice.getId())).thenReturn(0L);
        when(certificationRepository.countByOwnerId(alice.getId())).thenReturn(1L);
        when(socialLinkRepository.countByProfileId(profile.getId())).thenReturn(2L);

        MeAccountDto summary = service.getAccountSummary(alice.getId());
        assertEquals("alice", summary.getUsername());
        assertEquals("alice@example.com", summary.getEmail());
        assertEquals("Alice A", summary.getDisplayName());
        assertEquals(java.util.List.of("ROLE_USER"), summary.getRoles());
        assertTrue(summary.isEmailVerified());
        assertEquals(70, summary.getProfileCompletionPercent());
        assertEquals(2, summary.getCounts().getProjects());
        assertEquals(1, summary.getCounts().getExperiences());
        assertEquals(1, summary.getCounts().getEducation());
        assertEquals(3, summary.getCounts().getSkills());
        assertEquals(0, summary.getCounts().getAchievements());
        assertEquals(1, summary.getCounts().getCertifications());
        assertEquals(2, summary.getCounts().getSocialLinks());
    }

    @Test
    void accountSummaryWithoutProfileScoresZeroProfilePointsAndDoesNotCreateOne() {
        when(userRepository.findById(alice.getId())).thenReturn(Optional.of(alice));
        when(profileRepository.findByOwnerId(alice.getId())).thenReturn(Optional.empty());
        MeAccountDto summary = service.getAccountSummary(alice.getId());
        assertEquals(0, summary.getProfileCompletionPercent());
        assertEquals(0, summary.getCounts().getSocialLinks());
        assertFalse(summary.isEmailVerified());
        assertEquals(java.util.List.of("ROLE_USER"), summary.getRoles());
        verify(profileRepository, never()).save(any());
    }

    @Test
    void patchDisplayNameTrimsSavesAndReturnsSummary() {
        when(userRepository.findById(alice.getId())).thenReturn(Optional.of(alice));
        when(profileRepository.findByOwnerId(alice.getId())).thenReturn(Optional.empty());
        MeAccountUpdateRequest request = new MeAccountUpdateRequest();
        request.setDisplayName("  Alice Updated  ");
        MeAccountDto summary = service.updateDisplayName(alice.getId(), request);
        assertEquals("Alice Updated", summary.getDisplayName());
        assertEquals("Alice Updated", alice.getDisplayName());
        verify(userRepository).save(alice);

        MeAccountUpdateRequest blank = new MeAccountUpdateRequest();
        blank.setDisplayName("   ");
        assertThrows(BadRequestException.class,
                () -> service.updateDisplayName(alice.getId(), blank));
    }

    // ---------------------------------------------------------------

    private MeExperienceDto experienceDto() {
        MeExperienceDto dto = new MeExperienceDto();
        dto.setCompany("Acme");
        dto.setRole("Engineer");
        dto.setStartDate(LocalDate.of(2023, 1, 1));
        return dto;
    }

    private MeSkillDto skillDto() {
        MeSkillDto dto = new MeSkillDto();
        dto.setName("Java");
        dto.setCategory("Languages");
        dto.setProficiency(80);
        return dto;
    }

    private MeSocialLinkDto socialLinkDto() {
        MeSocialLinkDto dto = new MeSocialLinkDto();
        dto.setPlatform("GitHub");
        dto.setUrl("https://github.com/alice");
        return dto;
    }
}
