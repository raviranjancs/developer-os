package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.DsaNote;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ArticleStatus;
import com.raviranjan.os.domain.enums.LabStatus;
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
import com.raviranjan.os.repository.HomepageSectionRepository;
import com.raviranjan.os.repository.IntegrationAccountRepository;
import com.raviranjan.os.repository.LabExperimentRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.ResearchRepository;
import com.raviranjan.os.repository.SiteSettingRepository;
import com.raviranjan.os.repository.SkillRepository;
import com.raviranjan.os.repository.SocialLinkRepository;
import com.raviranjan.os.repository.UserAvatarRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Builds the public Showcase payload from one owner's draft content
 * (Phase 4). Every query is owner-scoped; only public fields are copied
 * (see {@link PublicPortfolioDto} for the exclusions). All of the owner's
 * non-deleted projects are included: user projects are always DRAFT at
 * row level, the portfolio publish snapshot is the public gate.
 *
 * <p>Phase 10 modules follow their own visibility: articles only when
 * PUBLISHED (and not soft-deleted), lab ACTIVE/COMPLETED (SHELVED stays
 * private), research except ARCHIVED, DSA problems with their notes
 * (explanation only, never solutionCode), all contribution stories, and
 * enabled GITHUB/LEETCODE/GFG integrations (provider + handle + derived
 * profile URL, never credentials).
 *
 * <p>Phase 8A: the payload also carries the portfolio's saved
 * {@code resumePreferences} (template/order/hidden, defaults when unset)
 * and each published article's {@code tags}, so the public resume and
 * writing cards match the owner's layout/tags after a (re-)publish; the
 * owner preview carries the same fields for the current draft.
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
    private final ArticleRepository articleRepository;
    private final LabExperimentRepository labRepository;
    private final ResearchRepository researchRepository;
    private final DsaProblemRepository dsaProblemRepository;
    private final DsaNoteRepository dsaNoteRepository;
    private final ContributionStoryRepository storyRepository;
    private final IntegrationAccountRepository integrationRepository;
    private final HomepageSectionRepository homepageSectionRepository;
    private final SiteSettingRepository siteSettingRepository;
    /** Phase 20 avatar bytes; null in legacy test constructors. */
    private final UserAvatarRepository userAvatarRepository;
    private final AvatarUrlResolver avatarUrlResolver;
    /** Phase 8A resume preferences; null in legacy test constructors. */
    private final ResumePreferenceService resumePreferenceService;

    @Autowired
    public PortfolioSnapshotBuilder(ProjectRepository projectRepository,
                                    ExperienceRepository experienceRepository,
                                    EducationRepository educationRepository,
                                    SkillRepository skillRepository,
                                    AchievementRepository achievementRepository,
                                    CertificationRepository certificationRepository,
                                    SocialLinkRepository socialLinkRepository,
                                    ArticleRepository articleRepository,
                                    LabExperimentRepository labRepository,
                                    ResearchRepository researchRepository,
                                    DsaProblemRepository dsaProblemRepository,
                                    DsaNoteRepository dsaNoteRepository,
                                    ContributionStoryRepository storyRepository,
                                    IntegrationAccountRepository integrationRepository,
                                    HomepageSectionRepository homepageSectionRepository,
                                    SiteSettingRepository siteSettingRepository,
                                    UserAvatarRepository userAvatarRepository,
                                    AvatarUrlResolver avatarUrlResolver,
                                    ResumePreferenceService resumePreferenceService) {
        this.projectRepository = projectRepository;
        this.experienceRepository = experienceRepository;
        this.educationRepository = educationRepository;
        this.skillRepository = skillRepository;
        this.achievementRepository = achievementRepository;
        this.certificationRepository = certificationRepository;
        this.socialLinkRepository = socialLinkRepository;
        this.articleRepository = articleRepository;
        this.labRepository = labRepository;
        this.researchRepository = researchRepository;
        this.dsaProblemRepository = dsaProblemRepository;
        this.dsaNoteRepository = dsaNoteRepository;
        this.storyRepository = storyRepository;
        this.integrationRepository = integrationRepository;
        this.homepageSectionRepository = homepageSectionRepository;
        this.siteSettingRepository = siteSettingRepository;
        this.userAvatarRepository = userAvatarRepository;
        this.avatarUrlResolver = avatarUrlResolver;
        this.resumePreferenceService = resumePreferenceService;
    }

    /** Pre-Phase-8A constructor (tests); resume preferences = defaults. */
    public PortfolioSnapshotBuilder(ProjectRepository projectRepository,
                                    ExperienceRepository experienceRepository,
                                    EducationRepository educationRepository,
                                    SkillRepository skillRepository,
                                    AchievementRepository achievementRepository,
                                    CertificationRepository certificationRepository,
                                    SocialLinkRepository socialLinkRepository,
                                    ArticleRepository articleRepository,
                                    LabExperimentRepository labRepository,
                                    ResearchRepository researchRepository,
                                    DsaProblemRepository dsaProblemRepository,
                                    DsaNoteRepository dsaNoteRepository,
                                    ContributionStoryRepository storyRepository,
                                    IntegrationAccountRepository integrationRepository,
                                    HomepageSectionRepository homepageSectionRepository,
                                    SiteSettingRepository siteSettingRepository,
                                    UserAvatarRepository userAvatarRepository,
                                    AvatarUrlResolver avatarUrlResolver) {
        this(projectRepository, experienceRepository, educationRepository, skillRepository,
                achievementRepository, certificationRepository, socialLinkRepository,
                articleRepository, labRepository, researchRepository, dsaProblemRepository,
                dsaNoteRepository, storyRepository, integrationRepository,
                homepageSectionRepository, siteSettingRepository, userAvatarRepository,
                avatarUrlResolver, null);
    }

    /** Pre-Phase-20 constructor (tests); avatar from profile row only. */
    public PortfolioSnapshotBuilder(ProjectRepository projectRepository,
                                    ExperienceRepository experienceRepository,
                                    EducationRepository educationRepository,
                                    SkillRepository skillRepository,
                                    AchievementRepository achievementRepository,
                                    CertificationRepository certificationRepository,
                                    SocialLinkRepository socialLinkRepository,
                                    ArticleRepository articleRepository,
                                    LabExperimentRepository labRepository,
                                    ResearchRepository researchRepository,
                                    DsaProblemRepository dsaProblemRepository,
                                    DsaNoteRepository dsaNoteRepository,
                                    ContributionStoryRepository storyRepository,
                                    IntegrationAccountRepository integrationRepository,
                                    HomepageSectionRepository homepageSectionRepository,
                                    SiteSettingRepository siteSettingRepository) {
        this(projectRepository, experienceRepository, educationRepository, skillRepository,
                achievementRepository, certificationRepository, socialLinkRepository,
                articleRepository, labRepository, researchRepository, dsaProblemRepository,
                dsaNoteRepository, storyRepository, integrationRepository,
                homepageSectionRepository, siteSettingRepository, null, null, null);
    }

    /** Pre-Phase-13 constructor (tests); homepage sections omitted. */
    public PortfolioSnapshotBuilder(ProjectRepository projectRepository,
                                    ExperienceRepository experienceRepository,
                                    EducationRepository educationRepository,
                                    SkillRepository skillRepository,
                                    AchievementRepository achievementRepository,
                                    CertificationRepository certificationRepository,
                                    SocialLinkRepository socialLinkRepository,
                                    ArticleRepository articleRepository,
                                    LabExperimentRepository labRepository,
                                    ResearchRepository researchRepository,
                                    DsaProblemRepository dsaProblemRepository,
                                    DsaNoteRepository dsaNoteRepository,
                                    ContributionStoryRepository storyRepository,
                                    IntegrationAccountRepository integrationRepository) {
        this(projectRepository, experienceRepository, educationRepository, skillRepository,
                achievementRepository, certificationRepository, socialLinkRepository,
                articleRepository, labRepository, researchRepository, dsaProblemRepository,
                dsaNoteRepository, storyRepository, integrationRepository, null, null);
    }

    public PublicPortfolioDto build(User user, Profile profile, String templateKey, Instant publishedAt) {
        return build(user, profile, templateKey, TemplateService.defaultThemeOptions(), publishedAt);
    }

    public PublicPortfolioDto build(User user, Profile profile, String templateKey,
                                    Map<String, String> themeOptions, Instant publishedAt,
                                    String portfolioSlug, String portfolioName) {
        // Legacy unscoped entry point; publish/preview pass portfolioId.
        PublicPortfolioDto base = buildScoped(user, profile, templateKey, themeOptions, publishedAt, null);
        return new PublicPortfolioDto(base.username(), base.templateKey(), base.themeOptions(),
                base.publishedAt(), base.profile(), base.projects(), base.experiences(),
                base.education(), base.skills(), base.achievements(), base.certifications(),
                base.socialLinks(), base.articles(), base.labExperiments(), base.research(),
                base.dsaProblems(), base.stories(), base.integrations(),
                portfolioSlug, portfolioName, base.homepageSections(), base.resume(),
                base.resumePreferences());
    }

    /** Phase 4: snapshot from one portfolio's content only. */
    public PublicPortfolioDto build(User user, Profile profile, String templateKey,
                                    Map<String, String> themeOptions, Instant publishedAt,
                                    String portfolioSlug, String portfolioName,
                                    UUID portfolioId, boolean isDefaultPortfolio) {
        var scope = new PortfolioContext.Scope(user.getId(), portfolioId, isDefaultPortfolio, false);
        PublicPortfolioDto base = buildScoped(user, profile, templateKey, themeOptions, publishedAt, scope);
        return new PublicPortfolioDto(base.username(), base.templateKey(), base.themeOptions(),
                base.publishedAt(), base.profile(), base.projects(), base.experiences(),
                base.education(), base.skills(), base.achievements(), base.certifications(),
                base.socialLinks(), base.articles(), base.labExperiments(), base.research(),
                base.dsaProblems(), base.stories(), base.integrations(),
                portfolioSlug, portfolioName, base.homepageSections(), base.resume(),
                base.resumePreferences());
    }

    public PublicPortfolioDto build(User user, Profile profile, String templateKey,
                                    Map<String, String> themeOptions, Instant publishedAt) {
        // Legacy entry point: unscoped (default-portfolio behaviour for
        // pre-Phase-4 callers/tests). Publish/preview use the scoped build.
        return buildScoped(user, profile, templateKey, themeOptions, publishedAt, null);
    }

    private PublicPortfolioDto buildScoped(User user, Profile profile, String templateKey,
                                    Map<String, String> themeOptions, Instant publishedAt,
                                    PortfolioContext.Scope scope) {
        UUID ownerId = user.getId();
        return new PublicPortfolioDto(
                user.getUsername(),
                templateKey,
                themeOptions != null ? themeOptions : TemplateService.defaultThemeOptions(),
                publishedAt,
                profileDto(user, profile, scope),
                scoped(scope, projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(ownerId))
                        .stream().map(p -> new PublicPortfolioDto.Project(
                                p.getSlug(), p.getTitle(), p.getShortSummary(), p.getFullDescription(),
                                p.getCategory(), p.getFeaturedImageUrl(), p.getLiveDemoUrl(),
                                p.getGithubRepoUrl(), p.isFeatured(), p.getDisplayOrder())).toList(),
                scoped(scope, experienceRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(ownerId))
                        .stream().map(e -> new PublicPortfolioDto.Experience(
                                e.getCompany(), e.getRole(), e.getEmploymentType(), e.getLocation(),
                                e.getStartDate(), e.getEndDate(), e.isCurrent(), e.getDescription(),
                                e.getResponsibilities(), e.getTechnologies(), e.getAchievements(),
                                e.getOfferLetterUrl(), e.getCertificateUrl(),
                                e.getDisplayOrder())).toList(),
                scoped(scope, educationRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(ownerId))
                        .stream().map(e -> new PublicPortfolioDto.Education(
                                e.getInstitution(), e.getDegree(), e.getField(), e.getStartDate(),
                                e.getEndDate(), e.getGrade(), e.getDescription(),
                                e.getDisplayOrder())).toList(),
                scoped(scope, skillRepository.findByOwnerIdOrderByDisplayOrderAscNameAsc(ownerId))
                        .stream().map(s -> new PublicPortfolioDto.Skill(
                                s.getName(),
                                s.getCategory() != null ? s.getCategory().getName() : null,
                                s.getDescription(), s.getIcon(), s.getProficiency(), s.isFeatured(),
                                s.getDisplayOrder(), s.getYearsExperience())).toList(),
                scoped(scope, achievementRepository.findByOwnerIdOrderByDisplayOrderAscDateDesc(ownerId))
                        .stream().map(a -> new PublicPortfolioDto.Achievement(
                                a.getTitle(), a.getCategory(), a.getOrganization(), a.getDate(),
                                a.getDescription(), a.getProofUrl(), a.getCertificate(),
                                a.isFeatured(), a.getDisplayOrder())).toList(),
                scoped(scope, certificationRepository.findByOwnerIdOrderByDisplayOrderAscIssueDateDesc(ownerId))
                        .stream().map(c -> new PublicPortfolioDto.Certification(
                                c.getTitle(), c.getIssuer(), c.getIssueDate(), c.getExpiryDate(),
                                c.getCredentialUrl(), c.isFeatured(), c.getDisplayOrder())).toList(),
                socialLinks(profile, scope),
                articles(ownerId, scope),
                labExperiments(ownerId, scope),
                research(ownerId, scope),
                dsaProblems(ownerId, scope),
                stories(ownerId, scope),
                integrations(ownerId),
                null, null,
                homepageSections(ownerId, scope),
                resumeOverrides(user, profile, scope),
                resumePreferences(ownerId, scope)
        );
    }

    private static <T extends com.raviranjan.os.domain.entity.PortfolioScoped> List<T> scoped(
            PortfolioContext.Scope scope, List<T> rows) {
        if (scope == null || rows == null) return rows == null ? List.of() : rows;
        return rows.stream()
                .filter(r -> PortfolioContext.matches(scope, r.getPortfolioId())).toList();
    }

    /** Phase 17: legacy resume header overrides from own site settings. */
    private PublicPortfolioDto.Resume resumeOverrides(User user, Profile profile, PortfolioContext.Scope scope) {
        UUID ownerId = user.getId();
        if (siteSettingRepository == null) return null;
        Map<String, String> values = new java.util.HashMap<>();
        scoped(scope, siteSettingRepository.findByOwnerId(ownerId)).forEach(setting -> {
            String key = MeSiteService.canonicalKey(ownerId, setting.getSettingKey());
            if (key != null && key.startsWith("resume") && setting.getSettingValue() != null
                    && !setting.getSettingValue().isBlank()) {
                values.put(key, setting.getSettingValue().trim());
            }
        });
        // Phase 21: email is opt-in for the resume specifically; it is
        // captured only when resumeShowEmail=true, never by default.
        boolean showEmail = "true".equalsIgnoreCase(values.get("resumeShowEmail"));
        String email = showEmail
                ? (profile.getEmail() != null && !profile.getEmail().isBlank()
                        ? profile.getEmail() : user.getEmail())
                : null;
        if (values.get("resumeFullName") == null && values.get("resumeHeadline") == null
                && values.get("resumeSummary") == null && email == null) return null;
        return new PublicPortfolioDto.Resume(
                values.get("resumeFullName"), values.get("resumeHeadline"),
                values.get("resumeSummary"), email);
    }

    /**
     * Phase 8A: saved resume template/order/hidden for this portfolio
     * (defaults when unset, or in legacy test wiring without the
     * service), captured into the snapshot/preview payload. Scoped like
     * the content: a non-default portfolio gets its own preferences,
     * never the default portfolio's.
     */
    private PublicPortfolioDto.ResumePreferences resumePreferences(
            UUID ownerId, PortfolioContext.Scope scope) {
        if (resumePreferenceService == null) {
            return new PublicPortfolioDto.ResumePreferences(
                    ResumePreferenceService.DEFAULT_TEMPLATE,
                    ResumePreferenceService.SECTIONS, List.of());
        }
        var dto = resumePreferenceService.getForPortfolio(ownerId,
                scope == null ? null : scope.portfolioId(),
                scope == null || scope.isDefault());
        return new PublicPortfolioDto.ResumePreferences(
                dto.template(), dto.sectionOrder(), dto.hiddenSections());
    }

    private List<PublicPortfolioDto.HomepageSection> homepageSections(UUID ownerId, PortfolioContext.Scope scope) {
        if (homepageSectionRepository == null) return List.of();
        return scoped(scope, homepageSectionRepository
                .findByOwnerIdOrderByDisplayOrderAscCreatedAtAsc(ownerId)).stream()
                .map(s -> new PublicPortfolioDto.HomepageSection(
                        MeSiteService.canonicalKey(ownerId, s.getSectionKey()),
                        s.getTitle(), s.getSubtitle(), s.getDisplayOrder(), s.isVisible()))
                .toList();
    }

    private List<PublicPortfolioDto.Article> articles(UUID ownerId, PortfolioContext.Scope scope) {
        return scoped(scope, articleRepository
                .findByOwnerIdAndStatusAndDeletedAtIsNullOrderByPublishedAtDescCreatedAtDesc(
                        ownerId, ArticleStatus.PUBLISHED))
                .stream().map(a -> new PublicPortfolioDto.Article(
                        a.getSlug(), a.getTitle(), a.getSummary(), a.getContent(),
                        a.getCoverImageUrl(), a.getPublishedAt(),
                        a.getReadingTimeMinutes(),
                        a.getTags() == null ? List.of()
                                : a.getTags().stream()
                                        .map(com.raviranjan.os.domain.entity.ArticleTag::getName)
                                        .filter(name -> name != null && !name.isBlank())
                                        .sorted(String.CASE_INSENSITIVE_ORDER).toList()))
                .toList();
    }

    private List<PublicPortfolioDto.LabExperiment> labExperiments(UUID ownerId, PortfolioContext.Scope scope) {
        return scoped(scope, labRepository.findByOwnerIdAndStatusInOrderByCreatedAtDesc(
                        ownerId, List.of(LabStatus.ACTIVE, LabStatus.COMPLETED)))
                .stream().map(e -> new PublicPortfolioDto.LabExperiment(
                        e.getSlug(), e.getTitle(), e.getObjective(), e.getDescription(),
                        e.getTechnologies(),
                        e.getStatus() != null ? e.getStatus().name() : null,
                        e.getProgress(), e.getResults(), e.getGithubUrl(), e.getDemoUrl(),
                        e.getLessonsLearned(), e.getConductedAt())).toList();
    }

    private List<PublicPortfolioDto.Research> research(UUID ownerId, PortfolioContext.Scope scope) {
        return scoped(scope, researchRepository.findByOwnerIdAndStatusInOrderByCreatedAtDesc(
                        ownerId, List.of(ResearchStatus.IN_PROGRESS,
                                ResearchStatus.SUBMITTED, ResearchStatus.PUBLISHED)))
                .stream().map(r -> new PublicPortfolioDto.Research(
                        r.getSlug(), r.getTitle(), r.getAbstractText(), r.getAuthors(),
                        r.getStatus() != null ? r.getStatus().name() : null,
                        r.getPublication(), r.getDoi(), r.getPdfUrl(), r.getGithubUrl(),
                        r.getMethodology(), r.getResults(), r.getPublishedDate())).toList();
    }

    private List<PublicPortfolioDto.DsaProblem> dsaProblems(UUID ownerId, PortfolioContext.Scope scope) {
        Map<UUID, List<DsaNote>> notesByProblem = scoped(scope, dsaNoteRepository
                .findByOwnerIdOrderByCreatedAtAsc(ownerId)).stream()
                .filter(n -> n.getProblem() != null && n.getProblem().getId() != null)
                .collect(Collectors.groupingBy(n -> n.getProblem().getId()));
        return scoped(scope, dsaProblemRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId))
                .stream().map(p -> new PublicPortfolioDto.DsaProblem(
                        p.getPlatform(), p.getExternalId(), p.getTitle(), p.getSlug(),
                        p.getDifficulty(), p.getProblemUrl(),
                        notesByProblem.getOrDefault(p.getId(), List.of()).stream()
                                .map(n -> new PublicPortfolioDto.DsaNote(
                                        n.getPattern(), n.getTimeComplexity(),
                                        n.getSpaceComplexity(), n.getExplanation()))
                                .toList()))
                .toList();
    }

    private List<PublicPortfolioDto.ContributionStory> stories(UUID ownerId, PortfolioContext.Scope scope) {
        return scoped(scope, storyRepository.findByOwnerIdOrderByContributionDateDescCreatedAtDesc(ownerId))
                .stream().map(s -> new PublicPortfolioDto.ContributionStory(
                        s.getRepository(), s.getTitle(), s.getWhatIContributed(),
                        s.getWhyIContributed(), s.getProblem(), s.getWhatILearned(),
                        s.getImpact(), s.getTechnologies(), s.getContributionDate(),
                        s.getPrUrl(), s.getIssueUrl())).toList();
    }

    private List<PublicPortfolioDto.Integration> integrations(UUID ownerId) {
        return integrationRepository.findByOwnerIdAndEnabledTrueOrderByProviderAsc(ownerId)
                .stream()
                .filter(a -> IntegrationProfileUrls.isUserConnectable(a.getProvider()))
                .map(a -> new PublicPortfolioDto.Integration(
                        a.getProvider().name(), a.getAccountIdentifier(),
                        IntegrationProfileUrls.profileUrl(
                                a.getProvider(), a.getAccountIdentifier())))
                .toList();
    }

    private PublicPortfolioDto.Profile profileDto(User user, Profile profile, PortfolioContext.Scope scope) {
        // Email is public only on explicit opt-in. The profile email wins;
        // the account email is the fallback so the toggle alone is enough.
        String email = null;
        if (profile.isEmailPublic()) {
            email = profile.getEmail() != null && !profile.getEmail().isBlank()
                    ? profile.getEmail() : user.getEmail();
        }
        return new PublicPortfolioDto.Profile(
                profile.getFullName(), profile.getHeadline(), profile.getBio(),
                avatarUrl(user, profile, scope), profile.getLocation(), email,
                profile.isAvailableForHire(), profile.getResumeUrl(),
                profile.getCoverImageUrl());
    }

    /**
     * Phase 20: uploaded avatar -> absolute API URL (when
     * SHILP_API_PUBLIC_BASE_URL is set; keeps snapshot JSON small) or a
     * data URL from stored bytes; otherwise the legacy profile value.
     */
    private String avatarUrl(User user, Profile profile, PortfolioContext.Scope scope) {
        if (userAvatarRepository != null && user.getId() != null) {
            var row = scope == null
                    ? userAvatarRepository.findByOwnerId(user.getId())
                    : scoped(scope, userAvatarRepository.findByOwnerIdOrderByCreatedAtAsc(user.getId()))
                            .stream().findFirst();
            if (row.isPresent()) {
                if (avatarUrlResolver != null) {
                    String url = avatarUrlResolver.publicAvatarUrl(
                            user.getUsername(), row.get().getUpdatedAt());
                    if (url != null) return url;
                }
                return "data:" + row.get().getContentType() + ";base64,"
                        + java.util.Base64.getEncoder()
                                .encodeToString(row.get().getImageData());
            }
        }
        return profile.getAvatarUrl();
    }

    private List<PublicPortfolioDto.SocialLink> socialLinks(Profile profile, PortfolioContext.Scope scope) {
        if (profile.getId() == null) return List.of();
        return scoped(scope, socialLinkRepository.findByProfileIdOrderByDisplayOrderAscCreatedAtAsc(profile.getId()))
                .stream().filter(l -> l.isVisible())
                .map(l -> new PublicPortfolioDto.SocialLink(
                        l.getPlatform(), l.getUrl(), l.getHandle(), l.getIconKey(),
                        l.getDisplayOrder())).toList();
    }
}
