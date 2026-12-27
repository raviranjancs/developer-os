package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.dto.showcase.PublicPortfolioDto;
import com.raviranjan.os.repository.AchievementRepository;
import com.raviranjan.os.repository.CertificationRepository;
import com.raviranjan.os.repository.EducationRepository;
import com.raviranjan.os.repository.ExperienceRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.SkillRepository;
import com.raviranjan.os.repository.SocialLinkRepository;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Builds the public Showcase payload from one owner's draft content
 * (Phase 4). Every query is owner-scoped; only public fields are copied
 * (see {@link PublicPortfolioDto} for the exclusions). All of the owner's
 * non-deleted projects are included: user projects are always DRAFT at
 * row level, the portfolio publish snapshot is the public gate.
 */
@Component
public class PortfolioSnapshotBuilder {

    private final ProjectRepository projectRepository;
    private final ExperienceRepository experienceRepository;
    private final EducationRepository educationRepository;
    private final SkillRepository skillRepository;
    private final AchievementRepository achievementRepository;
    private final CertificationRepository certificationRepository;
    private final SocialLinkRepository socialLinkRepository;

    public PortfolioSnapshotBuilder(ProjectRepository projectRepository,
                                    ExperienceRepository experienceRepository,
                                    EducationRepository educationRepository,
                                    SkillRepository skillRepository,
                                    AchievementRepository achievementRepository,
                                    CertificationRepository certificationRepository,
                                    SocialLinkRepository socialLinkRepository) {
        this.projectRepository = projectRepository;
        this.experienceRepository = experienceRepository;
        this.educationRepository = educationRepository;
        this.skillRepository = skillRepository;
        this.achievementRepository = achievementRepository;
        this.certificationRepository = certificationRepository;
        this.socialLinkRepository = socialLinkRepository;
    }

    public PublicPortfolioDto build(User user, Profile profile, String templateKey, Instant publishedAt) {
        return build(user, profile, templateKey, TemplateService.defaultThemeOptions(), publishedAt);
    }

    public PublicPortfolioDto build(User user, Profile profile, String templateKey,
                                    Map<String, String> themeOptions, Instant publishedAt) {
        UUID ownerId = user.getId();
        return new PublicPortfolioDto(
                user.getUsername(),
                templateKey,
                themeOptions != null ? themeOptions : TemplateService.defaultThemeOptions(),
                publishedAt,
                profileDto(user, profile),
                projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(ownerId)
                        .stream().map(p -> new PublicPortfolioDto.Project(
                                p.getSlug(), p.getTitle(), p.getShortSummary(), p.getFullDescription(),
                                p.getCategory(), p.getFeaturedImageUrl(), p.getLiveDemoUrl(),
                                p.getGithubRepoUrl(), p.isFeatured(), p.getDisplayOrder())).toList(),
                experienceRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(ownerId)
                        .stream().map(e -> new PublicPortfolioDto.Experience(
                                e.getCompany(), e.getRole(), e.getEmploymentType(), e.getLocation(),
                                e.getStartDate(), e.getEndDate(), e.isCurrent(), e.getDescription(),
                                e.getResponsibilities(), e.getTechnologies(), e.getAchievements(),
                                e.getDisplayOrder())).toList(),
                educationRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(ownerId)
                        .stream().map(e -> new PublicPortfolioDto.Education(
                                e.getInstitution(), e.getDegree(), e.getField(), e.getStartDate(),
                                e.getEndDate(), e.getGrade(), e.getDescription(),
                                e.getDisplayOrder())).toList(),
                skillRepository.findByOwnerIdOrderByDisplayOrderAscNameAsc(ownerId)
                        .stream().map(s -> new PublicPortfolioDto.Skill(
                                s.getName(),
                                s.getCategory() != null ? s.getCategory().getName() : null,
                                s.getDescription(), s.getIcon(), s.getProficiency(), s.isFeatured(),
                                s.getDisplayOrder(), s.getYearsExperience())).toList(),
                achievementRepository.findByOwnerIdOrderByDisplayOrderAscDateDesc(ownerId)
                        .stream().map(a -> new PublicPortfolioDto.Achievement(
                                a.getTitle(), a.getCategory(), a.getOrganization(), a.getDate(),
                                a.getDescription(), a.getProofUrl(), a.getCertificate(),
                                a.isFeatured(), a.getDisplayOrder())).toList(),
                certificationRepository.findByOwnerIdOrderByDisplayOrderAscIssueDateDesc(ownerId)
                        .stream().map(c -> new PublicPortfolioDto.Certification(
                                c.getTitle(), c.getIssuer(), c.getIssueDate(), c.getExpiryDate(),
                                c.getCredentialUrl(), c.isFeatured(), c.getDisplayOrder())).toList(),
                socialLinks(profile)
        );
    }

    private PublicPortfolioDto.Profile profileDto(User user, Profile profile) {
        // Email is public only on explicit opt-in. The profile email wins;
        // the account email is the fallback so the toggle alone is enough.
        String email = null;
        if (profile.isEmailPublic()) {
            email = profile.getEmail() != null && !profile.getEmail().isBlank()
                    ? profile.getEmail() : user.getEmail();
        }
        return new PublicPortfolioDto.Profile(
                profile.getFullName(), profile.getHeadline(), profile.getBio(),
                profile.getAvatarUrl(), profile.getLocation(), email,
                profile.isAvailableForHire(), profile.getResumeUrl());
    }

    private List<PublicPortfolioDto.SocialLink> socialLinks(Profile profile) {
        if (profile.getId() == null) return List.of();
        return socialLinkRepository.findByProfileIdOrderByDisplayOrderAscCreatedAtAsc(profile.getId())
                .stream().filter(l -> l.isVisible())
                .map(l -> new PublicPortfolioDto.SocialLink(
                        l.getPlatform(), l.getUrl(), l.getHandle(), l.getIconKey(),
                        l.getDisplayOrder())).toList();
    }
}
