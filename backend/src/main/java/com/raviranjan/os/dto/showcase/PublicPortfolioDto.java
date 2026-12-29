package com.raviranjan.os.dto.showcase;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Public Showcase payload (Phase 4): exactly what
 * {@code GET /api/v1/public/u/{username}} returns inside the ApiResponse
 * envelope, what publish stores as the snapshot JSON, and what the owner
 * preview returns for the current draft (with {@code publishedAt = null}).
 *
 * <p>Private by construction: no entity/account/owner ids, no phone, no
 * billing/settings. {@code profile.email} is non-null only when the owner
 * opted in via {@code profiles.email_public}. Experience offer-letter /
 * certificate URLs and certification credential ids are deliberately
 * excluded. Field names align with the Phase 2/3 {@code /me} DTOs.
 *
 * <p>Phase 5 adds {@code themeOptions} ({@code accent} + {@code mode}):
 * always present in new publish snapshots, previews and the public API.
 * Snapshots stored before Phase 5 have no such field; Jackson then passes
 * null and the compact constructor normalizes it to an empty map, so old
 * snapshots keep deserializing and serving.
 *
 * <p>Phase 10 adds the module lists ({@code articles}, {@code labExperiments},
 * {@code research}, {@code dsaProblems} with nested notes, {@code stories},
 * {@code integrations}); the same null-to-empty normalization keeps
 * pre-Phase-10 snapshots serving. DSA {@code solutionCode} and integration
 * credentials are deliberately excluded.
 *
 * <p>Phase 8A adds {@code resumePreferences} (template / section order /
 * hidden sections for the public resume, captured per portfolio at
 * publish/preview time) and article {@code tags} on snapshot articles,
 * so the public resume and writing cards match the owner's saved
 * layout/tags. Snapshots stored before Phase 8A have neither field:
 * {@code resumePreferences} deserializes as null (clients fall back to
 * the classic default layout) and article {@code tags} as an empty list.
 */
public record PublicPortfolioDto(
        String username,
        String templateKey,
        Map<String, String> themeOptions,
        Instant publishedAt,
        Profile profile,
        List<Project> projects,
        List<Experience> experiences,
        List<Education> education,
        List<Skill> skills,
        List<Achievement> achievements,
        List<Certification> certifications,
        List<SocialLink> socialLinks,
        List<Article> articles,
        List<LabExperiment> labExperiments,
        List<Research> research,
        List<DsaProblem> dsaProblems,
        List<ContributionStory> stories,
        List<Integration> integrations,
        String portfolioSlug,
        String portfolioName,
        List<HomepageSection> homepageSections,
        Resume resume,
        ResumePreferences resumePreferences
) {
    /** Pre-Phase-11 constructor (default portfolio). */
    public PublicPortfolioDto(String username, String templateKey,
            Map<String, String> themeOptions, Instant publishedAt, Profile profile,
            List<Project> projects, List<Experience> experiences, List<Education> education,
            List<Skill> skills, List<Achievement> achievements,
            List<Certification> certifications, List<SocialLink> socialLinks,
            List<Article> articles, List<LabExperiment> labExperiments,
            List<Research> research, List<DsaProblem> dsaProblems,
            List<ContributionStory> stories, List<Integration> integrations) {
        this(username, templateKey, themeOptions, publishedAt, profile, projects,
                experiences, education, skills, achievements, certifications,
                socialLinks, articles, labExperiments, research, dsaProblems,
                stories, integrations, null, null, List.of(), null, null);
    }

    /** Pre-Phase-13 constructor (no homepage sections in snapshot). */
    public PublicPortfolioDto(String username, String templateKey,
            Map<String, String> themeOptions, Instant publishedAt, Profile profile,
            List<Project> projects, List<Experience> experiences, List<Education> education,
            List<Skill> skills, List<Achievement> achievements,
            List<Certification> certifications, List<SocialLink> socialLinks,
            List<Article> articles, List<LabExperiment> labExperiments,
            List<Research> research, List<DsaProblem> dsaProblems,
            List<ContributionStory> stories, List<Integration> integrations,
            String portfolioSlug, String portfolioName) {
        this(username, templateKey, themeOptions, publishedAt, profile, projects,
                experiences, education, skills, achievements, certifications,
                socialLinks, articles, labExperiments, research, dsaProblems,
                stories, integrations, portfolioSlug, portfolioName, List.of(), null, null);
    }

    public PublicPortfolioDto {
        // Pre-Phase-5 snapshots have no themeOptions field (null here);
        // normalize to an empty map so the field is always present.
        themeOptions = themeOptions == null ? Map.of() : new LinkedHashMap<>(themeOptions);
        // Same for lists added after a snapshot was stored (Phase 10):
        // missing fields deserialize as null and become empty lists.
        projects = projects == null ? List.of() : projects;
        experiences = experiences == null ? List.of() : experiences;
        education = education == null ? List.of() : education;
        skills = skills == null ? List.of() : skills;
        achievements = achievements == null ? List.of() : achievements;
        certifications = certifications == null ? List.of() : certifications;
        socialLinks = socialLinks == null ? List.of() : socialLinks;
        articles = articles == null ? List.of() : articles;
        labExperiments = labExperiments == null ? List.of() : labExperiments;
        research = research == null ? List.of() : research;
        dsaProblems = dsaProblems == null ? List.of() : dsaProblems;
        stories = stories == null ? List.of() : stories;
        integrations = integrations == null ? List.of() : integrations;
        homepageSections = homepageSections == null ? List.of() : homepageSections;
    }

    /** Pre-Phase-17 constructor (no resume overrides in snapshot). */
    public PublicPortfolioDto(String username, String templateKey,
            Map<String, String> themeOptions, Instant publishedAt, Profile profile,
            List<Project> projects, List<Experience> experiences, List<Education> education,
            List<Skill> skills, List<Achievement> achievements,
            List<Certification> certifications, List<SocialLink> socialLinks,
            List<Article> articles, List<LabExperiment> labExperiments,
            List<Research> research, List<DsaProblem> dsaProblems,
            List<ContributionStory> stories, List<Integration> integrations,
            String portfolioSlug, String portfolioName,
            List<HomepageSection> homepageSections) {
        this(username, templateKey, themeOptions, publishedAt, profile, projects,
                experiences, education, skills, achievements, certifications,
                socialLinks, articles, labExperiments, research, dsaProblems,
                stories, integrations, portfolioSlug, portfolioName,
                homepageSections, null, null);
    }

    /** Pre-Phase-8A constructor (no resume preferences in snapshot). */
    public PublicPortfolioDto(String username, String templateKey,
            Map<String, String> themeOptions, Instant publishedAt, Profile profile,
            List<Project> projects, List<Experience> experiences, List<Education> education,
            List<Skill> skills, List<Achievement> achievements,
            List<Certification> certifications, List<SocialLink> socialLinks,
            List<Article> articles, List<LabExperiment> labExperiments,
            List<Research> research, List<DsaProblem> dsaProblems,
            List<ContributionStory> stories, List<Integration> integrations,
            String portfolioSlug, String portfolioName,
            List<HomepageSection> homepageSections, Resume resume) {
        this(username, templateKey, themeOptions, publishedAt, profile, projects,
                experiences, education, skills, achievements, certifications,
                socialLinks, articles, labExperiments, research, dsaProblems,
                stories, integrations, portfolioSlug, portfolioName,
                homepageSections, resume, null);
    }

    /**
     * Phase 17 legacy resume-builder overrides (blank fields fall back to
     * profile fullName/headline/bio when the resume is generated).
     * Null on snapshots published before Phase 17.
     */
    public record Resume(String fullName, String headline, String summary, String email) {
        public Resume(String fullName, String headline, String summary) {
            this(fullName, headline, summary, null);
        }
    }

    /**
     * Phase 8A resume template/layout captured from the owner's saved
     * per-portfolio preferences at publish/preview time, so the public
     * /u/{username}/resume honours template, section order and hidden
     * sections. Null on snapshots published before Phase 8A (classic
     * default layout). Values are validated on write by
     * ResumePreferenceService; clients still normalize defensively.
     */
    public record ResumePreferences(
            String template,
            List<String> sectionOrder,
            List<String> hiddenSections
    ) {
        public ResumePreferences {
            template = template == null || template.isBlank() ? "classic" : template;
            sectionOrder = sectionOrder == null ? List.of() : List.copyOf(sectionOrder);
            hiddenSections = hiddenSections == null ? List.of() : List.copyOf(hiddenSections);
        }
    }

    /** Phase 13 homepage builder order/visibility (canonical section keys). */
    public record HomepageSection(
            String sectionKey,
            String title,
            String subtitle,
            int displayOrder,
            boolean visible
    ) {}

    public record Profile(
            String fullName,
            String headline,
            String bio,
            String avatarUrl,
            String location,
            String email,
            boolean availableForHire,
            String resumeUrl,
            // VEYRA Phase 2 cover banner; null on snapshots published
            // before it (Jackson passes null for the missing field).
            String coverImageUrl
    ) {
        /** Pre-Phase-2 constructor (no cover). */
        public Profile(String fullName, String headline, String bio, String avatarUrl,
                String location, String email, boolean availableForHire, String resumeUrl) {
            this(fullName, headline, bio, avatarUrl, location, email,
                    availableForHire, resumeUrl, null);
        }
    }

    public record Project(
            String slug,
            String title,
            String shortSummary,
            String fullDescription,
            String category,
            String featuredImageUrl,
            String liveDemoUrl,
            String githubRepoUrl,
            boolean featured,
            int displayOrder
    ) {}

    public record Experience(
            String company,
            String role,
            String employmentType,
            String location,
            LocalDate startDate,
            LocalDate endDate,
            boolean current,
            String description,
            String responsibilities,
            String technologies,
            String achievements,
            // Phase 18: internship verification links (legacy oneaios
            // "Offer Letters & Completion Certificates Verified").
            // Null on snapshots published before Phase 18.
            String offerLetterUrl,
            String certificateUrl,
            int displayOrder
    ) {}

    public record Education(
            String institution,
            String degree,
            String field,
            LocalDate startDate,
            LocalDate endDate,
            String grade,
            String description,
            int displayOrder
    ) {}

    public record Skill(
            String name,
            String category,
            String description,
            String icon,
            int proficiency,
            boolean featured,
            int displayOrder,
            BigDecimal yearsExperience
    ) {}

    public record Achievement(
            String title,
            String category,
            String organization,
            LocalDate date,
            String description,
            String proofUrl,
            String certificate,
            boolean featured,
            int displayOrder
    ) {}

    public record Certification(
            String title,
            String issuer,
            LocalDate issueDate,
            LocalDate expiryDate,
            String credentialUrl,
            boolean featured,
            int displayOrder
    ) {}

    public record SocialLink(
            String platform,
            String url,
            String handle,
            String iconKey,
            int displayOrder
    ) {}

    /**
     * Published articles only (status PUBLISHED, not soft-deleted).
     * {@code tags} are the Phase 8A tag display names (sorted,
     * case-insensitive) for the writing cards; empty on snapshots
     * published before Phase 8A.
     */
    public record Article(
            String slug,
            String title,
            String summary,
            String content,
            String coverImageUrl,
            Instant publishedAt,
            int readingTimeMinutes,
            List<String> tags
    ) {
        public Article {
            tags = tags == null ? List.of() : List.copyOf(tags);
        }

        /** Pre-Phase-8A constructor (no tags in snapshot). */
        public Article(String slug, String title, String summary, String content,
                String coverImageUrl, Instant publishedAt, int readingTimeMinutes) {
            this(slug, title, summary, content, coverImageUrl, publishedAt,
                    readingTimeMinutes, List.of());
        }
    }

    /** ACTIVE / COMPLETED lab experiments (SHELVED stays private). */
    public record LabExperiment(
            String slug,
            String title,
            String objective,
            String description,
            String technologies,
            String status,
            int progress,
            String results,
            String githubUrl,
            String demoUrl,
            String lessonsLearned,
            LocalDate conductedAt
    ) {}

    /** IN_PROGRESS / SUBMITTED / PUBLISHED research (ARCHIVED excluded). */
    public record Research(
            String slug,
            String title,
            String abstractText,
            String authors,
            String status,
            String publication,
            String doi,
            String pdfUrl,
            String githubUrl,
            String methodology,
            String results,
            LocalDate publishedDate
    ) {}

    public record DsaProblem(
            String platform,
            String externalId,
            String title,
            String slug,
            String difficulty,
            String problemUrl,
            List<DsaNote> notes
    ) {
        public DsaProblem {
            notes = notes == null ? List.of() : notes;
        }
    }

    /** Public note view: pattern/complexities/explanation, never solutionCode. */
    public record DsaNote(
            String pattern,
            String timeComplexity,
            String spaceComplexity,
            String explanation
    ) {}

    public record ContributionStory(
            String repository,
            String title,
            String whatIContributed,
            String whyIContributed,
            String problem,
            String whatILearned,
            String impact,
            String technologies,
            LocalDate contributionDate,
            String prUrl,
            String issueUrl
    ) {}

    /** Enabled GITHUB / LEETCODE / GFG accounts; never credentials. */
    public record Integration(
            String provider,
            String accountIdentifier,
            String profileUrl
    ) {}
}
