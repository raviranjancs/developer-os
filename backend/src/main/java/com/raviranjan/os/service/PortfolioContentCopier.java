package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.*;
import com.raviranjan.os.repository.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.function.Function;

/**
 * VEYRA Phase 4 duplicate: deep-copies the main content of one
 * portfolio into another (same owner) in the caller's transaction.
 * New ids everywhere; skill categories, DSA problems, the profile
 * (for social links) and project technologies/sub-resources are
 * remapped to the copies. Globally-unique slugs (articles/lab/
 * research) get a -copy suffix until free; per-portfolio uniques
 * (project slug, skill/category names) are preserved as-is.
 * The legacy ai_configurations.api_key is never copied (BYOK keys
 * live per-user in user_ai_keys).
 */
@Component
@Transactional
public class PortfolioContentCopier {

    private final ProfileRepository profileRepository;
    private final ProjectRepository projectRepository;
    private final SkillCategoryRepository skillCategoryRepository;
    private final SkillRepository skillRepository;
    private final ExperienceRepository experienceRepository;
    private final EducationRepository educationRepository;
    private final AchievementRepository achievementRepository;
    private final CertificationRepository certificationRepository;
    private final ArticleRepository articleRepository;
    private final LabExperimentRepository labRepository;
    private final ResearchRepository researchRepository;
    private final DsaProblemRepository dsaProblemRepository;
    private final DsaNoteRepository dsaNoteRepository;
    private final ContributionStoryRepository storyRepository;
    private final HomepageSectionRepository homepageSectionRepository;
    private final SiteSettingRepository siteSettingRepository;
    private final AiConfigurationRepository aiConfigurationRepository;
    private final SocialLinkRepository socialLinkRepository;
    private final UserAvatarRepository userAvatarRepository;
    private final ProjectMilestoneRepository milestoneRepository;
    private final ProjectTaskRepository taskRepository;
    private final ProjectDecisionRepository decisionRepository;
    private final ProjectChangelogRepository changelogRepository;

    public PortfolioContentCopier(ProfileRepository profileRepository,
                                  ProjectRepository projectRepository,
                                  SkillCategoryRepository skillCategoryRepository,
                                  SkillRepository skillRepository,
                                  ExperienceRepository experienceRepository,
                                  EducationRepository educationRepository,
                                  AchievementRepository achievementRepository,
                                  CertificationRepository certificationRepository,
                                  ArticleRepository articleRepository,
                                  LabExperimentRepository labRepository,
                                  ResearchRepository researchRepository,
                                  DsaProblemRepository dsaProblemRepository,
                                  DsaNoteRepository dsaNoteRepository,
                                  ContributionStoryRepository storyRepository,
                                  HomepageSectionRepository homepageSectionRepository,
                                  SiteSettingRepository siteSettingRepository,
                                  AiConfigurationRepository aiConfigurationRepository,
                                  SocialLinkRepository socialLinkRepository,
                                  UserAvatarRepository userAvatarRepository,
                                  ProjectMilestoneRepository milestoneRepository,
                                  ProjectTaskRepository taskRepository,
                                  ProjectDecisionRepository decisionRepository,
                                  ProjectChangelogRepository changelogRepository) {
        this.profileRepository = profileRepository;
        this.projectRepository = projectRepository;
        this.skillCategoryRepository = skillCategoryRepository;
        this.skillRepository = skillRepository;
        this.experienceRepository = experienceRepository;
        this.educationRepository = educationRepository;
        this.achievementRepository = achievementRepository;
        this.certificationRepository = certificationRepository;
        this.articleRepository = articleRepository;
        this.labRepository = labRepository;
        this.researchRepository = researchRepository;
        this.dsaProblemRepository = dsaProblemRepository;
        this.dsaNoteRepository = dsaNoteRepository;
        this.storyRepository = storyRepository;
        this.homepageSectionRepository = homepageSectionRepository;
        this.siteSettingRepository = siteSettingRepository;
        this.aiConfigurationRepository = aiConfigurationRepository;
        this.socialLinkRepository = socialLinkRepository;
        this.userAvatarRepository = userAvatarRepository;
        this.milestoneRepository = milestoneRepository;
        this.taskRepository = taskRepository;
        this.decisionRepository = decisionRepository;
        this.changelogRepository = changelogRepository;
    }

    /** Copy source portfolio content into target; returns rows copied. */
    public int copy(UUID ownerId, Portfolio source, Portfolio target) {
        var sourceScope = new PortfolioContext.Scope(ownerId, source.getId(), source.isDefault(), false);
        int copied = 0;

        // Profile (+ social links + avatar)
        Profile newProfile = null;
        var targetScope = new PortfolioContext.Scope(ownerId, target.getId(), target.isDefault(), false);
        Profile seeded = inScope(targetScope,
                profileRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId))
                .stream().findFirst().orElse(null);
        for (Profile p : inScope(sourceScope, profileRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId))) {
            Profile profileCopy = clone(p, target);
            if (seeded != null) profileCopy.setId(seeded.getId()); // reuse create-seeded row
            newProfile = save(profileRepository, profileCopy);
            copied++;
            for (SocialLink link : inScope(sourceScope,
                    socialLinkRepository.findByProfileIdOrderByDisplayOrderAscCreatedAtAsc(p.getId()))) {
                SocialLink copy = clone(link, target);
                copy.setProfile(newProfile);
                save(socialLinkRepository, copy);
                copied++;
            }
            break; // one profile per portfolio
        }
        for (UserAvatar avatar : inScope(sourceScope, userAvatarRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId))) {
            save(userAvatarRepository, clone(avatar, target));
            copied++;
            break;
        }

        // Skill categories -> skills (remap category)
        Map<UUID, SkillCategory> categories = new HashMap<>();
        for (SkillCategory c : inScope(sourceScope,
                skillCategoryRepository.findByOwnerIdOrderByDisplayOrderAscCreatedAtAsc(ownerId))) {
            SkillCategory copy = save(skillCategoryRepository, clone(c, target));
            categories.put(c.getId(), copy);
            copied++;
        }
        Map<UUID, Skill> skills = new HashMap<>();
        for (Skill s : inScope(sourceScope, skillRepository.findByOwnerIdOrderByDisplayOrderAscNameAsc(ownerId))) {
            Skill copy = clone(s, target);
            if (s.getCategory() != null) {
                copy.setCategory(categories.getOrDefault(s.getCategory().getId(), s.getCategory()));
            }
            skills.put(s.getId(), save(skillRepository, copy));
            copied++;
        }

        // Projects (+ technologies remap + sub-resources)
        for (Project p : inScope(sourceScope,
                projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(ownerId))) {
            Project copy = clone(p, target);
            Set<Skill> technologies = new HashSet<>();
            if (p.getTechnologies() != null) {
                for (Skill tech : p.getTechnologies()) {
                    Skill mapped = skills.get(tech.getId());
                    if (mapped != null) technologies.add(mapped);
                }
            }
            copy.setTechnologies(technologies);
            Project saved = save(projectRepository, copy);
            copied++;
            Map<UUID, ProjectMilestone> milestones = new HashMap<>();
            for (ProjectMilestone m : milestoneRepository.findByProjectIdOrderByDisplayOrderAsc(p.getId())) {
                ProjectMilestone mc = clonePlain(m);
                mc.setProject(saved);
                milestones.put(m.getId(), save(milestoneRepository, mc));
                copied++;
            }
            for (ProjectTask t : taskRepository.findByProjectIdOrderByDisplayOrderAsc(p.getId())) {
                ProjectTask tc = clonePlain(t);
                tc.setProject(saved);
                if (t.getMilestone() != null) tc.setMilestone(milestones.get(t.getMilestone().getId()));
                save(taskRepository, tc);
                copied++;
            }
            for (ProjectDecision d : decisionRepository.findByProjectIdOrderByDecidedAtDesc(p.getId())) {
                ProjectDecision dc = clonePlain(d);
                dc.setProject(saved);
                save(decisionRepository, dc);
                copied++;
            }
            for (ProjectChangelog c : changelogRepository.findByProjectIdOrderByReleasedAtDesc(p.getId())) {
                ProjectChangelog cc = clonePlain(c);
                cc.setProject(saved);
                save(changelogRepository, cc);
                copied++;
            }
        }

        copied += copyAll(sourceScope, target,
                experienceRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(ownerId),
                e -> save(experienceRepository, e));
        copied += copyAll(sourceScope, target,
                educationRepository.findByOwnerIdOrderByDisplayOrderAscStartDateDesc(ownerId),
                e -> save(educationRepository, e));
        copied += copyAll(sourceScope, target,
                achievementRepository.findByOwnerIdOrderByDisplayOrderAscDateDesc(ownerId),
                e -> save(achievementRepository, e));
        copied += copyAll(sourceScope, target,
                certificationRepository.findByOwnerIdOrderByDisplayOrderAscIssueDateDesc(ownerId),
                e -> save(certificationRepository, e));
        copied += copyAll(sourceScope, target,
                storyRepository.findByOwnerIdOrderByContributionDateDescCreatedAtDesc(ownerId),
                e -> save(storyRepository, e));

        // Globally-unique slugs get a copy suffix.
        for (Article a : inScope(sourceScope, articleRepository.findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(ownerId))) {
            Article copy = clone(a, target);
            copy.setSlug(uniqueGlobalSlug(a.getSlug(), articleRepository::existsBySlug));
            save(articleRepository, copy);
            copied++;
        }
        for (LabExperiment l : inScope(sourceScope, labRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId))) {
            LabExperiment copy = clone(l, target);
            copy.setSlug(uniqueGlobalSlug(l.getSlug(), labRepository::existsBySlug));
            save(labRepository, copy);
            copied++;
        }
        for (Research r : inScope(sourceScope, researchRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId))) {
            Research copy = clone(r, target);
            copy.setSlug(uniqueGlobalSlug(r.getSlug(), researchRepository::existsBySlug));
            save(researchRepository, copy);
            copied++;
        }

        // DSA problems -> notes (remap problem)
        Map<UUID, DsaProblem> problems = new HashMap<>();
        for (DsaProblem p : inScope(sourceScope, dsaProblemRepository.findByOwnerIdOrderByCreatedAtDesc(ownerId))) {
            problems.put(p.getId(), save(dsaProblemRepository, clone(p, target)));
            copied++;
        }
        for (DsaNote n : inScope(sourceScope, dsaNoteRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId))) {
            DsaNote copy = clone(n, target);
            if (n.getProblem() != null) {
                DsaProblem mapped = problems.get(n.getProblem().getId());
                if (mapped == null) continue; // note for a problem outside this portfolio
                copy.setProblem(mapped);
            }
            save(dsaNoteRepository, copy);
            copied++;
        }

        // Homepage sections + site settings: stored keys re-suffixed for target.
        for (HomepageSection s : inScope(sourceScope,
                homepageSectionRepository.findByOwnerIdOrderByDisplayOrderAscCreatedAtAsc(ownerId))) {
            HomepageSection copy = clone(s, target);
            copy.setSectionKey(MeSiteService.canonicalKey(ownerId, s.getSectionKey())
                    + "#" + ownerId + "#" + target.getId());
            save(homepageSectionRepository, copy);
            copied++;
        }
        for (SiteSetting s : inScope(sourceScope, siteSettingRepository.findByOwnerId(ownerId))) {
            SiteSetting copy = clone(s, target);
            copy.setSettingKey(MeSiteService.canonicalKey(ownerId, s.getSettingKey())
                    + "#" + ownerId + "#" + target.getId());
            save(siteSettingRepository, copy);
            copied++;
        }

        for (AiConfiguration c : inScope(sourceScope, aiConfigurationRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId))) {
            AiConfiguration copy = clone(c, target);
            copy.setApiKey(null); // never duplicate a stored credential
            save(aiConfigurationRepository, copy);
            copied++;
            break;
        }
        return copied;
    }

    private <T extends PortfolioScoped> int copyAll(PortfolioContext.Scope scope, Portfolio target,
                                                    List<T> rows, Function<T, T> saver) {
        int n = 0;
        for (T row : inScope(scope, rows)) {
            @SuppressWarnings("unchecked") T copy = (T) clone(row, target);
            saver.apply(copy);
            n++;
        }
        return n;
    }

    private static <T extends PortfolioScoped> List<T> inScope(PortfolioContext.Scope scope, List<T> rows) {
        if (rows == null) return List.of();
        return rows.stream().filter(r -> PortfolioContext.matches(scope, r.getPortfolioId())).toList();
    }

    private static String uniqueGlobalSlug(String slug, java.util.function.Predicate<String> exists) {
        if (slug == null) return null;
        String candidate = slug + "-copy";
        int n = 2;
        while (exists.test(candidate)) candidate = slug + "-copy-" + n++;
        return candidate;
    }

    private static <T> T save(org.springframework.data.jpa.repository.JpaRepository<T, UUID> repo, T entity) {
        return repo.save(entity);
    }

    /** Shallow field copy into a fresh instance, stamped to target portfolio. */
    static <T extends PortfolioScoped> T clone(T source, Portfolio target) {
        T copy = clonePlain(source);
        copy.setPortfolioId(target.getId());
        return copy;
    }

    /**
     * Copies scalar fields only: id/timestamps reset, collections and
     * entity references are left to the caller to remap.
     */
    static <T> T clonePlain(T source) {
        try {
            @SuppressWarnings("unchecked")
            T copy = (T) source.getClass().getDeclaredConstructor().newInstance();
            for (Class<?> type = source.getClass(); type != null && type != Object.class;
                 type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers()) || Modifier.isFinal(field.getModifiers())) continue;
                    if (field.getName().equals("id") || field.getName().equals("createdAt")
                            || field.getName().equals("updatedAt")) continue;
                    if (Collection.class.isAssignableFrom(field.getType())
                            || Map.class.isAssignableFrom(field.getType())) continue;
                    if (com.raviranjan.os.common.BaseEntity.class.isAssignableFrom(field.getType())) continue;
                    field.setAccessible(true);
                    Object value = field.get(source);
                    if (value instanceof byte[] bytes) value = bytes.clone();
                    field.set(copy, value);
                }
            }
            if (copy instanceof com.raviranjan.os.common.BaseEntity entity) {
                entity.setId(null);
                entity.setCreatedAt(java.time.Instant.now());
                entity.setUpdatedAt(java.time.Instant.now());
            }
            return copy;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not copy " + source.getClass().getSimpleName(), e);
        }
    }
}
