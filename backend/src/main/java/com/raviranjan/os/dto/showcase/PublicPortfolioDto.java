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
        List<SocialLink> socialLinks
) {
    public PublicPortfolioDto {
        // Pre-Phase-5 snapshots have no themeOptions field (null here);
        // normalize to an empty map so the field is always present.
        themeOptions = themeOptions == null ? Map.of() : new LinkedHashMap<>(themeOptions);
    }

    public record Profile(
            String fullName,
            String headline,
            String bio,
            String avatarUrl,
            String location,
            String email,
            boolean availableForHire,
            String resumeUrl
    ) {}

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
}
