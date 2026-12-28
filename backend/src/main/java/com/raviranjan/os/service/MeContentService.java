package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Achievement;
import com.raviranjan.os.domain.entity.Certification;
import com.raviranjan.os.domain.entity.Education;
import com.raviranjan.os.domain.entity.Experience;
import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Role;
import com.raviranjan.os.domain.entity.Skill;
import com.raviranjan.os.domain.entity.SkillCategory;
import com.raviranjan.os.domain.entity.SocialLink;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.dto.me.MeAccountDto;
import com.raviranjan.os.dto.me.MeAccountUpdateRequest;
import com.raviranjan.os.dto.me.MeAchievementDto;
import com.raviranjan.os.dto.me.MeCertificationDto;
import com.raviranjan.os.dto.me.MeEducationDto;
import com.raviranjan.os.dto.me.MeExperienceDto;
import com.raviranjan.os.dto.me.MeSkillDto;
import com.raviranjan.os.dto.me.MeSocialLinkDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.AchievementRepository;
import com.raviranjan.os.repository.ArticleRepository;
import com.raviranjan.os.repository.CertificationRepository;
import com.raviranjan.os.repository.ResearchRepository;
import com.raviranjan.os.repository.LabExperimentRepository;
import com.raviranjan.os.repository.DsaProblemRepository;
import com.raviranjan.os.repository.ContributionStoryRepository;
import com.raviranjan.os.repository.EducationRepository;
import com.raviranjan.os.repository.ExperienceRepository;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.SkillCategoryRepository;
import com.raviranjan.os.repository.SkillRepository;
import com.raviranjan.os.repository.SocialLinkRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Phase 3 dashboard content: owner-scoped CRUD for experiences, education,
 * skills, achievements, certifications and social links, plus the account
 * summary. The owner id always comes from the authenticated principal;
 * every query is scoped by it, and another user's row is indistinguishable
 * from a missing one (404, never 403).
 *
 * PUT is a full replacement of editable fields (omitted optional fields
 * clear / fall back to the documented defaults), matching HTTP semantics.
 *
 * Skills: the client sends a category NAME string. The service
 * find-or-creates a SkillCategory row owned by the caller with that name,
 * so users never share or mutate each other's (or the legacy owner's)
 * categories. Skill names must be unique per owner (400 on duplicates).
 */
@Service
@Transactional
public class MeContentService {

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final ProjectRepository projectRepository;
    private final ExperienceRepository experienceRepository;
    private final EducationRepository educationRepository;
    private final SkillRepository skillRepository;
    private final SkillCategoryRepository skillCategoryRepository;
    private final AchievementRepository achievementRepository;
    private final CertificationRepository certificationRepository;
    private final SocialLinkRepository socialLinkRepository;
    private final ArticleRepository articleRepository;
    private final LabExperimentRepository labRepository;
    private final ResearchRepository researchRepository;
    private final DsaProblemRepository dsaProblemRepository;
    private final ContributionStoryRepository storyRepository;

    @Autowired
    public MeContentService(UserRepository userRepository, ProfileRepository profileRepository,
                            ProjectRepository projectRepository, ExperienceRepository experienceRepository,
                            EducationRepository educationRepository, SkillRepository skillRepository,
                            SkillCategoryRepository skillCategoryRepository,
                            AchievementRepository achievementRepository,
                            CertificationRepository certificationRepository,
                            SocialLinkRepository socialLinkRepository,
                            ArticleRepository articleRepository,
                            LabExperimentRepository labRepository,
                            ResearchRepository researchRepository,
                            DsaProblemRepository dsaProblemRepository,
                            ContributionStoryRepository storyRepository) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.projectRepository = projectRepository;
        this.experienceRepository = experienceRepository;
        this.educationRepository = educationRepository;
        this.skillRepository = skillRepository;
        this.skillCategoryRepository = skillCategoryRepository;
        this.achievementRepository = achievementRepository;
        this.certificationRepository = certificationRepository;
        this.socialLinkRepository = socialLinkRepository;
        this.articleRepository = articleRepository;
        this.labRepository = labRepository;
        this.researchRepository = researchRepository;
        this.dsaProblemRepository = dsaProblemRepository;
        this.storyRepository = storyRepository;
    }

    /** Pre-Phase-17 constructor (tests); module counts stay 0. */
    public MeContentService(UserRepository userRepository, ProfileRepository profileRepository,
                            ProjectRepository projectRepository, ExperienceRepository experienceRepository,
                            EducationRepository educationRepository, SkillRepository skillRepository,
                            SkillCategoryRepository skillCategoryRepository,
                            AchievementRepository achievementRepository,
                            CertificationRepository certificationRepository,
                            SocialLinkRepository socialLinkRepository) {
        this(userRepository, profileRepository, projectRepository, experienceRepository,
                educationRepository, skillRepository, skillCategoryRepository,
                achievementRepository, certificationRepository, socialLinkRepository,
                null, null, null, null, null);
    }

    // ------------------------------------------------------------------
    // Account summary
    // ------------------------------------------------------------------

    /**
     * Completion formula (100 points, all from real data):
     * profile fields 60 = fullName 10 + headline 15 + bio 15 + avatarUrl 5
     *   + location 5 + currentFocus 5 + resumeUrl 5 (non-blank counts);
     * content presence 40 = at least one project 15 + at least one
     *   skill 15 + at least one experience 10.
     * Reading the summary never creates a profile; a user who has not
     * opened their profile yet simply scores 0 on the profile fields.
     */
    public MeAccountDto getAccountSummary(UUID ownerId) {
        User user = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Profile profile = profileRepository.findByOwnerId(ownerId).orElse(null);

        MeAccountDto.Counts counts = new MeAccountDto.Counts();
        counts.setProjects(projectRepository.countByOwnerIdAndDeletedAtIsNull(ownerId));
        counts.setExperiences(experienceRepository.countByOwnerId(ownerId));
        counts.setEducation(educationRepository.countByOwnerId(ownerId));
        counts.setSkills(skillRepository.countByOwnerId(ownerId));
        counts.setAchievements(achievementRepository.countByOwnerId(ownerId));
        counts.setCertifications(certificationRepository.countByOwnerId(ownerId));
        counts.setSocialLinks(profile == null ? 0 : socialLinkRepository.countByProfileId(profile.getId()));
        if (articleRepository != null) {
            counts.setArticles(articleRepository.countByOwnerIdAndDeletedAtIsNull(ownerId));
            counts.setLabExperiments(labRepository.countByOwnerId(ownerId));
            counts.setResearch(researchRepository.countByOwnerId(ownerId));
            counts.setDsaProblems(dsaProblemRepository.countByOwnerId(ownerId));
            counts.setStories(storyRepository.countByOwnerId(ownerId));
        }

        int completion = 0;
        if (profile != null) {
            if (notBlank(profile.getFullName())) completion += 10;
            if (notBlank(profile.getHeadline())) completion += 15;
            if (notBlank(profile.getBio())) completion += 15;
            if (notBlank(profile.getAvatarUrl())) completion += 5;
            if (notBlank(profile.getLocation())) completion += 5;
            if (notBlank(profile.getCurrentFocus())) completion += 5;
            if (notBlank(profile.getResumeUrl())) completion += 5;
        }
        if (counts.getProjects() > 0) completion += 15;
        if (counts.getSkills() > 0) completion += 15;
        if (counts.getExperiences() > 0) completion += 10;

        // Effective roles: ROLE_USER is always granted to platform users
        // (see UserPrincipal.create), even before a role row is assigned.
        TreeSet<String> roles = new TreeSet<>();
        roles.add("ROLE_USER");
        if (user.getRoles() != null) {
            for (Role role : user.getRoles()) {
                if (role != null && notBlank(role.getName())) roles.add(role.getName().trim());
            }
        }

        MeAccountDto dto = new MeAccountDto();
        dto.setUsername(user.getUsername());
        dto.setEmail(user.getEmail());
        dto.setDisplayName(user.getDisplayName());
        dto.setRoles(List.copyOf(roles));
        dto.setEmailVerified(user.getEmailVerifiedAt() != null);
        dto.setProfileCompletionPercent(completion);
        dto.setCounts(counts);
        return dto;
    }

    public MeAccountDto updateDisplayName(UUID ownerId, MeAccountUpdateRequest request) {
        String displayName = requireText(request == null ? null : request.getDisplayName(), "Display name");
        User user = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setDisplayName(displayName);
        userRepository.save(user);
        return getAccountSummary(ownerId);
    }

    // ------------------------------------------------------------------
    // Experiences
    // ------------------------------------------------------------------

    public List<MeExperienceDto> listExperiences(UUID ownerId) {
        return PortfolioContext.filter(ownerId, experienceRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeExperienceDto getExperience(UUID ownerId, UUID id) {
        return toDto(ownedExperience(ownerId, id));
    }

    public MeExperienceDto createExperience(UUID ownerId, MeExperienceDto dto) {
        Experience experience = new Experience();
        PortfolioContext.requireWritable(ownerId);
        experience.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, experience);
        apply(dto, experience);
        return toDto(experienceRepository.save(experience));
    }

    public MeExperienceDto updateExperience(UUID ownerId, UUID id, MeExperienceDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Experience experience = ownedExperience(ownerId, id);
        apply(dto, experience);
        return toDto(experienceRepository.save(experience));
    }

    public void deleteExperience(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        experienceRepository.delete(ownedExperience(ownerId, id));
    }

    private Experience ownedExperience(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, experienceRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Experience not found")), "Experience");
    }

    private void apply(MeExperienceDto dto, Experience e) {
        e.setCompany(requireText(dto.getCompany(), "Company"));
        e.setRole(requireText(dto.getRole(), "Role"));
        e.setEmploymentType(notBlank(dto.getEmploymentType()) ? dto.getEmploymentType().trim() : "FULL_TIME");
        e.setLocation(blankToNull(dto.getLocation()));
        e.setStartDate(requireDate(dto.getStartDate(), "Start date"));
        boolean current = Boolean.TRUE.equals(dto.getCurrent());
        e.setCurrent(current);
        // A current role has no end date; otherwise end must not precede start.
        e.setEndDate(current ? null : checkedEnd(dto.getStartDate(), dto.getEndDate(), "End date"));
        e.setDescription(blankToNull(dto.getDescription()));
        e.setResponsibilities(blankToNull(dto.getResponsibilities()));
        e.setTechnologies(blankToNull(dto.getTechnologies()));
        e.setAchievements(blankToNull(dto.getAchievements()));
        e.setOfferLetterUrl(blankToNull(dto.getOfferLetterUrl()));
        e.setCertificateUrl(blankToNull(dto.getCertificateUrl()));
        e.setDisplayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0);
    }

    private MeExperienceDto toDto(Experience e) {
        MeExperienceDto dto = new MeExperienceDto();
        dto.setId(e.getId());
        dto.setCompany(e.getCompany());
        dto.setRole(e.getRole());
        dto.setEmploymentType(e.getEmploymentType());
        dto.setLocation(e.getLocation());
        dto.setStartDate(e.getStartDate());
        dto.setEndDate(e.getEndDate());
        dto.setCurrent(e.isCurrent());
        dto.setDescription(e.getDescription());
        dto.setResponsibilities(e.getResponsibilities());
        dto.setTechnologies(e.getTechnologies());
        dto.setAchievements(e.getAchievements());
        dto.setOfferLetterUrl(e.getOfferLetterUrl());
        dto.setCertificateUrl(e.getCertificateUrl());
        dto.setDisplayOrder(e.getDisplayOrder());
        dto.setCreatedAt(e.getCreatedAt());
        dto.setUpdatedAt(e.getUpdatedAt());
        return dto;
    }

    // ------------------------------------------------------------------
    // Education
    // ------------------------------------------------------------------

    public List<MeEducationDto> listEducation(UUID ownerId) {
        return PortfolioContext.filter(ownerId, educationRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeEducationDto getEducation(UUID ownerId, UUID id) {
        return toDto(ownedEducation(ownerId, id));
    }

    public MeEducationDto createEducation(UUID ownerId, MeEducationDto dto) {
        Education education = new Education();
        PortfolioContext.requireWritable(ownerId);
        education.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, education);
        apply(dto, education);
        return toDto(educationRepository.save(education));
    }

    public MeEducationDto updateEducation(UUID ownerId, UUID id, MeEducationDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Education education = ownedEducation(ownerId, id);
        apply(dto, education);
        return toDto(educationRepository.save(education));
    }

    public void deleteEducation(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        educationRepository.delete(ownedEducation(ownerId, id));
    }

    private Education ownedEducation(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, educationRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Education not found")), "Education");
    }

    private void apply(MeEducationDto dto, Education e) {
        e.setInstitution(requireText(dto.getInstitution(), "Institution"));
        e.setDegree(requireText(dto.getDegree(), "Degree"));
        e.setField(requireText(dto.getField(), "Field"));
        e.setStartDate(requireDate(dto.getStartDate(), "Start date"));
        e.setEndDate(checkedEnd(dto.getStartDate(), dto.getEndDate(), "End date"));
        e.setGrade(blankToNull(dto.getGrade()));
        e.setDescription(blankToNull(dto.getDescription()));
        e.setDisplayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0);
    }

    private MeEducationDto toDto(Education e) {
        MeEducationDto dto = new MeEducationDto();
        dto.setId(e.getId());
        dto.setInstitution(e.getInstitution());
        dto.setDegree(e.getDegree());
        dto.setField(e.getField());
        dto.setStartDate(e.getStartDate());
        dto.setEndDate(e.getEndDate());
        dto.setGrade(e.getGrade());
        dto.setDescription(e.getDescription());
        dto.setDisplayOrder(e.getDisplayOrder());
        dto.setCreatedAt(e.getCreatedAt());
        dto.setUpdatedAt(e.getUpdatedAt());
        return dto;
    }

    // ------------------------------------------------------------------
    // Skills (category = name string, find-or-create owned category)
    // ------------------------------------------------------------------

    public List<MeSkillDto> listSkills(UUID ownerId) {
        return PortfolioContext.filter(ownerId, skillRepository.findByOwnerIdOrderByDisplayOrderAscNameAsc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeSkillDto getSkill(UUID ownerId, UUID id) {
        return toDto(ownedSkill(ownerId, id));
    }

    public MeSkillDto createSkill(UUID ownerId, MeSkillDto dto) {
        Skill skill = new Skill();
        PortfolioContext.requireWritable(ownerId);
        skill.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, skill);
        apply(ownerId, dto, skill);
        return toDto(skillRepository.save(skill));
    }

    public MeSkillDto updateSkill(UUID ownerId, UUID id, MeSkillDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Skill skill = ownedSkill(ownerId, id);
        apply(ownerId, dto, skill);
        return toDto(skillRepository.save(skill));
    }

    public void deleteSkill(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        Skill skill = ownedSkill(ownerId, id);
        // Unlink from any projects first so the join table cannot block deletion.
        if (skill.getRelatedProjects() != null) {
            skill.getRelatedProjects().forEach(p -> {
                if (p.getTechnologies() != null) p.getTechnologies().remove(skill);
            });
            skill.getRelatedProjects().clear();
        }
        skillRepository.delete(skill);
    }

    private Skill ownedSkill(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, skillRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Skill not found")), "Skill");
    }

    private void apply(UUID ownerId, MeSkillDto dto, Skill skill) {
        String name = requireText(dto.getName(), "Skill name");
        // Unique per portfolio (case-insensitive); other portfolios/users may reuse.
        (PortfolioContext.forOwner(ownerId) == null
                ? skillRepository.findByOwnerIdAndNameIgnoreCase(ownerId, name).stream().toList()
                : PortfolioContext.filter(ownerId,
                        skillRepository.findByOwnerIdAndNameIgnoreCaseOrderByCreatedAtAsc(ownerId, name)))
                .stream()
                .filter(existing -> !existing.getId().equals(skill.getId()))
                .findFirst()
                .ifPresent(existing -> {
                    throw new BadRequestException("You already have a skill named '" + name + "'");
                });
        skill.setName(name);
        skill.setCategory(resolveOwnedCategory(ownerId, requireText(dto.getCategory(), "Category")));
        skill.setDescription(blankToNull(dto.getDescription()));
        skill.setIcon(blankToNull(dto.getIcon()));
        int proficiency = dto.getProficiency() != null ? dto.getProficiency() : 0;
        if (proficiency < 0 || proficiency > 100) {
            throw new BadRequestException("Proficiency must be between 0 and 100");
        }
        skill.setProficiency(proficiency);
        skill.setFeatured(Boolean.TRUE.equals(dto.getFeatured()));
        skill.setDisplayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0);
        BigDecimal years = dto.getYearsExperience() != null ? dto.getYearsExperience() : BigDecimal.ZERO;
        if (years.signum() < 0) throw new BadRequestException("Years of experience cannot be negative");
        skill.setYearsExperience(years);
    }

    private SkillCategory resolveOwnedCategory(UUID ownerId, String categoryName) {
        var existing = PortfolioContext.forOwner(ownerId) == null
                ? skillCategoryRepository.findByOwnerIdAndNameIgnoreCase(ownerId, categoryName)
                : PortfolioContext.filter(ownerId, skillCategoryRepository
                        .findByOwnerIdAndNameIgnoreCaseOrderByCreatedAtAsc(ownerId, categoryName))
                        .stream().findFirst();
        return existing.orElseGet(() -> {
                    SkillCategory category = new SkillCategory();
                    PortfolioContext.requireWritable(ownerId);
                    category.setOwnerId(ownerId);
                    PortfolioContext.stamp(ownerId, category);
                    category.setName(categoryName);
                    category.setSlug(uniqueCategorySlug(ownerId, categoryName));
                    category.setDescription(categoryName);
                    category.setDisplayOrder(0);
                    return skillCategoryRepository.save(category);
                });
    }

    /**
     * Slug is globally unique in the legacy schema, so suffix with the
     * owner id fragment when the plain slug is already taken (by the
     * legacy owner or another user). Migration V10 additionally moves
     * uniqueness to per-owner indexes.
     */
    private String uniqueCategorySlug(UUID ownerId, String categoryName) {
        String base = categoryName.toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isBlank()) base = "category";
        if (base.length() > 80) base = base.substring(0, 80);
        if (!skillCategoryRepository.existsBySlug(base)) return base;
        String suffixed = base + "-" + ownerId.toString().substring(0, 8);
        String slug = suffixed;
        int counter = 2;
        while (skillCategoryRepository.existsBySlug(slug)) {
            slug = suffixed + "-" + counter++;
        }
        return slug;
    }

    private MeSkillDto toDto(Skill s) {
        MeSkillDto dto = new MeSkillDto();
        dto.setId(s.getId());
        dto.setName(s.getName());
        if (s.getCategory() != null) {
            dto.setCategory(s.getCategory().getName());
            dto.setCategoryId(s.getCategory().getId());
        }
        dto.setDescription(s.getDescription());
        dto.setIcon(s.getIcon());
        dto.setProficiency(s.getProficiency());
        dto.setFeatured(s.isFeatured());
        dto.setDisplayOrder(s.getDisplayOrder());
        dto.setYearsExperience(s.getYearsExperience());
        dto.setCreatedAt(s.getCreatedAt());
        dto.setUpdatedAt(s.getUpdatedAt());
        return dto;
    }

    // ------------------------------------------------------------------
    // Achievements
    // ------------------------------------------------------------------

    public List<MeAchievementDto> listAchievements(UUID ownerId) {
        return PortfolioContext.filter(ownerId, achievementRepository.findByOwnerIdOrderByDisplayOrderAscDateDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeAchievementDto getAchievement(UUID ownerId, UUID id) {
        return toDto(ownedAchievement(ownerId, id));
    }

    public MeAchievementDto createAchievement(UUID ownerId, MeAchievementDto dto) {
        Achievement achievement = new Achievement();
        PortfolioContext.requireWritable(ownerId);
        achievement.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, achievement);
        apply(dto, achievement);
        return toDto(achievementRepository.save(achievement));
    }

    public MeAchievementDto updateAchievement(UUID ownerId, UUID id, MeAchievementDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Achievement achievement = ownedAchievement(ownerId, id);
        apply(dto, achievement);
        return toDto(achievementRepository.save(achievement));
    }

    public void deleteAchievement(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        achievementRepository.delete(ownedAchievement(ownerId, id));
    }

    private Achievement ownedAchievement(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, achievementRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Achievement not found")), "Achievement");
    }

    private void apply(MeAchievementDto dto, Achievement a) {
        a.setTitle(requireText(dto.getTitle(), "Title"));
        a.setCategory(blankToNull(dto.getCategory()));
        a.setOrganization(requireText(dto.getOrganization(), "Organization"));
        a.setDate(requireDate(dto.getDate(), "Date"));
        a.setDescription(blankToNull(dto.getDescription()));
        a.setProofUrl(blankToNull(dto.getProofUrl()));
        a.setCertificate(blankToNull(dto.getCertificate()));
        a.setFeatured(Boolean.TRUE.equals(dto.getFeatured()));
        a.setDisplayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0);
    }

    private MeAchievementDto toDto(Achievement a) {
        MeAchievementDto dto = new MeAchievementDto();
        dto.setId(a.getId());
        dto.setTitle(a.getTitle());
        dto.setCategory(a.getCategory());
        dto.setOrganization(a.getOrganization());
        dto.setDate(a.getDate());
        dto.setDescription(a.getDescription());
        dto.setProofUrl(a.getProofUrl());
        dto.setCertificate(a.getCertificate());
        dto.setFeatured(a.isFeatured());
        dto.setDisplayOrder(a.getDisplayOrder());
        dto.setCreatedAt(a.getCreatedAt());
        dto.setUpdatedAt(a.getUpdatedAt());
        return dto;
    }

    // ------------------------------------------------------------------
    // Certifications
    // ------------------------------------------------------------------

    public List<MeCertificationDto> listCertifications(UUID ownerId) {
        return PortfolioContext.filter(ownerId, certificationRepository.findByOwnerIdOrderByDisplayOrderAscIssueDateDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeCertificationDto getCertification(UUID ownerId, UUID id) {
        return toDto(ownedCertification(ownerId, id));
    }

    public MeCertificationDto createCertification(UUID ownerId, MeCertificationDto dto) {
        Certification certification = new Certification();
        PortfolioContext.requireWritable(ownerId);
        certification.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, certification);
        apply(dto, certification);
        return toDto(certificationRepository.save(certification));
    }

    public MeCertificationDto updateCertification(UUID ownerId, UUID id, MeCertificationDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Certification certification = ownedCertification(ownerId, id);
        apply(dto, certification);
        return toDto(certificationRepository.save(certification));
    }

    public void deleteCertification(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        certificationRepository.delete(ownedCertification(ownerId, id));
    }

    private Certification ownedCertification(UUID ownerId, UUID id) {
        return PortfolioContext.requireInScope(ownerId, certificationRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Certification not found")), "Certification");
    }

    private void apply(MeCertificationDto dto, Certification c) {
        c.setTitle(requireText(dto.getTitle(), "Title"));
        c.setIssuer(requireText(dto.getIssuer(), "Issuer"));
        c.setIssueDate(requireDate(dto.getIssueDate(), "Issue date"));
        c.setExpiryDate(checkedEnd(dto.getIssueDate(), dto.getExpiryDate(), "Expiry date"));
        c.setCredentialId(blankToNull(dto.getCredentialId()));
        c.setCredentialUrl(blankToNull(dto.getCredentialUrl()));
        c.setFeatured(Boolean.TRUE.equals(dto.getFeatured()));
        c.setDisplayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0);
    }

    private MeCertificationDto toDto(Certification c) {
        MeCertificationDto dto = new MeCertificationDto();
        dto.setId(c.getId());
        dto.setTitle(c.getTitle());
        dto.setIssuer(c.getIssuer());
        dto.setIssueDate(c.getIssueDate());
        dto.setExpiryDate(c.getExpiryDate());
        dto.setCredentialId(c.getCredentialId());
        dto.setCredentialUrl(c.getCredentialUrl());
        dto.setFeatured(c.isFeatured());
        dto.setDisplayOrder(c.getDisplayOrder());
        dto.setCreatedAt(c.getCreatedAt());
        dto.setUpdatedAt(c.getUpdatedAt());
        return dto;
    }

    // ------------------------------------------------------------------
    // Social links (scoped via the caller's own profile, created on demand)
    // ------------------------------------------------------------------

    public List<MeSocialLinkDto> listSocialLinks(UUID ownerId) {
        Profile profile = profileOrCreate(ownerId);
        if (profile.getId() == null) return List.of();
        return PortfolioContext.filter(ownerId,
                        socialLinkRepository.findByProfileIdOrderByDisplayOrderAscCreatedAtAsc(profile.getId()))
                .stream().map(this::toDto).toList();
    }

    public MeSocialLinkDto getSocialLink(UUID ownerId, UUID id) {
        return toDto(ownedSocialLink(ownerId, id));
    }

    public MeSocialLinkDto createSocialLink(UUID ownerId, MeSocialLinkDto dto) {
        PortfolioContext.requireWritable(ownerId);
        SocialLink link = new SocialLink();
        link.setProfile(profileOrCreate(ownerId));
        PortfolioContext.stamp(ownerId, link);
        apply(dto, link);
        return toDto(socialLinkRepository.save(link));
    }

    public MeSocialLinkDto updateSocialLink(UUID ownerId, UUID id, MeSocialLinkDto dto) {
        PortfolioContext.requireWritable(ownerId);
        SocialLink link = ownedSocialLink(ownerId, id);
        apply(dto, link);
        return toDto(socialLinkRepository.save(link));
    }

    public void deleteSocialLink(UUID ownerId, UUID id) {
        PortfolioContext.requireWritable(ownerId);
        socialLinkRepository.delete(ownedSocialLink(ownerId, id));
    }

    private SocialLink ownedSocialLink(UUID ownerId, UUID id) {
        Profile profile = profileOrCreate(ownerId);
        if (profile.getId() == null) throw new ResourceNotFoundException("Social link not found");
        return PortfolioContext.requireInScope(ownerId,
                socialLinkRepository.findByIdAndProfileId(id, profile.getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Social link not found")),
                "Social link");
    }

    /** Mirrors MeService.getProfile: first access creates an empty own profile. */
    private Profile profileOrCreate(UUID ownerId) {
        var scope = PortfolioContext.forOwner(ownerId);
        if (scope != null) {
            var scoped = PortfolioContext.filter(ownerId,
                    profileRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId));
            if (!scoped.isEmpty()) return scoped.get(0);
            if (scope.locked()) {
                // Read-only locked portfolio without a profile row yet:
                // transient empty profile, never persisted on a read.
                Profile transientProfile = new Profile();
                transientProfile.setOwnerId(ownerId);
                transientProfile.setPortfolioId(scope.portfolioId());
                transientProfile.setFullName("");
                transientProfile.setHeadline("");
                transientProfile.setBio("");
                return transientProfile;
            }
        } else {
            var existing = profileRepository.findByOwnerId(ownerId);
            if (existing.isPresent()) return existing.get();
        }
        User user = userRepository.findById(ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        Profile profile = new Profile();
        profile.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, profile);
        profile.setFullName(user.getDisplayName() != null ? user.getDisplayName() : user.getUsername());
        profile.setHeadline("");
        profile.setBio("");
        return profileRepository.save(profile);
    }

    private void apply(MeSocialLinkDto dto, SocialLink link) {
        link.setPlatform(requireText(dto.getPlatform(), "Platform"));
        link.setUrl(requireText(dto.getUrl(), "URL"));
        link.setHandle(blankToNull(dto.getHandle()));
        link.setIconKey(blankToNull(dto.getIconKey()));
        link.setDisplayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0);
        link.setVisible(dto.getVisible() == null || dto.getVisible());
    }

    private MeSocialLinkDto toDto(SocialLink link) {
        MeSocialLinkDto dto = new MeSocialLinkDto();
        dto.setId(link.getId());
        dto.setPlatform(link.getPlatform());
        dto.setUrl(link.getUrl());
        dto.setHandle(link.getHandle());
        dto.setIconKey(link.getIconKey());
        dto.setDisplayOrder(link.getDisplayOrder());
        dto.setVisible(link.isVisible());
        dto.setCreatedAt(link.getCreatedAt());
        dto.setUpdatedAt(link.getUpdatedAt());
        return dto;
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new BadRequestException(label + " is required");
        }
        return value.trim();
    }

    private LocalDate requireDate(LocalDate value, String label) {
        if (value == null) throw new BadRequestException(label + " is required");
        return value;
    }

    private LocalDate checkedEnd(LocalDate start, LocalDate end, String label) {
        if (end != null && start != null && end.isBefore(start)) {
            throw new BadRequestException(label + " cannot be before the start date");
        }
        return end;
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
