package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ProjectStatus;
import com.raviranjan.os.dto.me.MeProfileDto;
import com.raviranjan.os.dto.me.MeProjectDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.RateLimitExceededException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.domain.entity.UserAvatar;
import com.raviranjan.os.repository.ProfileRepository;
import com.raviranjan.os.repository.UserAvatarRepository;
import com.raviranjan.os.repository.ProjectRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * User-scoped dashboard slice (Phase 2 proof of isolation). The owner id
 * always comes from the authenticated principal; every query is scoped by
 * it, and another user's row is indistinguishable from a missing one (404).
 */
@Service
@Transactional
public class MeService {

    /** Avatar upload cap: 2MB image (stored as a base64 data URL). */
    public static final int MAX_AVATAR_BYTES = 2 * 1024 * 1024;

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final ProjectRepository projectRepository;
    /** Phase 13 audit; null in unit tests using the legacy constructor. */
    private final OwnerNotificationService ownerNotificationService;
    /** Phase 20 avatar bytes table; null in legacy unit tests. */
    private final UserAvatarRepository userAvatarRepository;
    private final AvatarUrlResolver avatarUrlResolver;

    @org.springframework.beans.factory.annotation.Autowired
    public MeService(UserRepository userRepository, ProfileRepository profileRepository,
                     ProjectRepository projectRepository,
                     OwnerNotificationService ownerNotificationService,
                     UserAvatarRepository userAvatarRepository,
                     AvatarUrlResolver avatarUrlResolver) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.projectRepository = projectRepository;
        this.ownerNotificationService = ownerNotificationService;
        this.userAvatarRepository = userAvatarRepository;
        this.avatarUrlResolver = avatarUrlResolver;
    }

    public MeService(UserRepository userRepository, ProfileRepository profileRepository,
                     ProjectRepository projectRepository,
                     OwnerNotificationService ownerNotificationService) {
        this(userRepository, profileRepository, projectRepository,
                ownerNotificationService, null, null);
    }

    /** Legacy constructor (pre-Phase-13 unit tests): no audit entries. */
    public MeService(UserRepository userRepository, ProfileRepository profileRepository,
                     ProjectRepository projectRepository) {
        this(userRepository, profileRepository, projectRepository, null);
    }

    public MeProfileDto getProfile(UUID ownerId) {
        return toDto(profileOrCreate(ownerId), ownerId);
    }

    public MeProfileDto updateProfile(UUID ownerId, MeProfileDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Profile profile = profileOrCreate(ownerId);
        if (dto.getFullName() != null && !dto.getFullName().isBlank()) profile.setFullName(dto.getFullName().trim());
        if (dto.getHeadline() != null) profile.setHeadline(dto.getHeadline().trim());
        if (dto.getBio() != null) profile.setBio(dto.getBio());
        if (dto.getAvatarUrl() != null) applyAvatarUrlInput(ownerId, profile, dto.getAvatarUrl());
        if (dto.getLocation() != null) profile.setLocation(blankToNull(dto.getLocation()));
        if (dto.getEmail() != null) profile.setEmail(blankToNull(dto.getEmail()));
        if (dto.getEmailPublic() != null) profile.setEmailPublic(dto.getEmailPublic());
        if (dto.getAvailableForHire() != null) profile.setAvailableForHire(dto.getAvailableForHire());
        if (dto.getCurrentFocus() != null) profile.setCurrentFocus(blankToNull(dto.getCurrentFocus()));
        if (dto.getResumeUrl() != null) profile.setResumeUrl(validateHttpUrl(dto.getResumeUrl(), "resumeUrl"));
        if (dto.getCoverImageUrl() != null) profile.setCoverImageUrl(validateCoverImageUrl(dto.getCoverImageUrl()));
        if (dto.getProfileVisibility() != null) profile.setProfileVisibility(dto.getProfileVisibility());
        Profile saved = profileRepository.save(profile);
        if (ownerNotificationService != null) {
            ownerNotificationService.audit(ownerId,
                    userRepository.findById(ownerId).map(User::getUsername).orElse("user"),
                    "UPDATE", "Profile", saved.getId().toString());
        }
        return toDto(saved, ownerId);
    }

    /**
     * PUT-profile avatarUrl rules: a plain URL must be <=500 chars; a
     * data URL must be a jpeg/png/webp image within the upload cap.
     * Anything else points the client at the upload endpoint instead of
     * silently truncating.
     */
    public static String validateAvatarUrl(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        if (value.startsWith("data:")) {
            boolean okType = value.startsWith("data:image/jpeg;base64,")
                    || value.startsWith("data:image/png;base64,")
                    || value.startsWith("data:image/webp;base64,");
            // base64 expands bytes by ~4/3; cap the encoded length.
            int maxEncoded = (MAX_AVATAR_BYTES / 3 + 1) * 4 + 64;
            if (!okType || value.length() > maxEncoded) {
                throw new BadRequestException("Avatar data URL must be a JPEG, PNG or WebP "
                        + "image up to 2MB. Use POST /api/v1/me/profile/avatar to upload.");
            }
            return value;
        }
        if (value.length() > 500) {
            throw new BadRequestException("avatarUrl must be at most 500 characters. "
                    + "Use POST /api/v1/me/profile/avatar to upload an image.");
        }
        if (!value.matches("https?://[^\\s]+")) {
            // Blocks javascript:/data:text/html and other XSS-y schemes.
            throw new BadRequestException(
                    "avatarUrl must be an http(s) URL or an uploaded image.");
        }
        return value;
    }

    /**
     * PUT-profile avatarUrl semantics (Phase 20):
     * - our own avatar endpoint URL echoed back by the web form: no-op
     * - blank: clears the external URL only (uploaded picture stays)
     * - data URL: decoded into the user_avatars table (no V18 needed)
     * - external http(s) URL: stored on the profile, uploaded row removed
     *   so the explicit URL is what shows
     */
    private void applyAvatarUrlInput(UUID ownerId, Profile profile, String raw) {
        if (AvatarUrlResolver.isOwnAvatarEndpointUrl(raw != null ? raw.trim() : null)) {
            return;
        }
        String validated = validateAvatarUrl(raw);
        if (validated == null) {
            profile.setAvatarUrl(null);
            return;
        }
        if (validated.startsWith("data:")) {
            var image = AvatarService.decodeDataUrl(validated, null);
            if (image == null) {
                throw new BadRequestException("Avatar data URL must be a JPEG, PNG or WebP "
                        + "image up to 2MB. Use POST /api/v1/me/profile/avatar to upload.");
            }
            storeAvatarBytes(ownerId, image.bytes(), image.contentType());
            if (userAvatarRepository != null) profile.setAvatarUrl(null);
            return;
        }
        profile.setAvatarUrl(validated);
        if (userAvatarRepository != null) {
            deleteScopedAvatar(ownerId);
        }
    }

    private void storeAvatarBytes(UUID ownerId, byte[] bytes, String mime) {
        if (userAvatarRepository == null) {
            // Legacy unit-test path only; production always has the table.
            Profile profile = profileOrCreate(ownerId);
            profile.setAvatarUrl("data:" + mime + ";base64,"
                    + java.util.Base64.getEncoder().encodeToString(bytes));
            profileRepository.save(profile);
            return;
        }
        UserAvatar row = scopedAvatar(ownerId).orElseGet(UserAvatar::new);
        row.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, row);
        row.setContentType(mime);
        row.setImageData(bytes);
        userAvatarRepository.save(row);
    }

    /**
     * POST /api/v1/me/profile/avatar: store the uploaded image bytes in
     * user_avatars (created by ddl-auto; no manual migration). Declared
     * content type must match the magic bytes; jpeg/png/webp, max 2MB.
     */
    private final java.util.Map<UUID, java.util.Deque<Instant>> avatarUploadBuckets =
            new java.util.concurrent.ConcurrentHashMap<>();

    public MeProfileDto uploadAvatar(UUID ownerId, byte[] bytes, String contentType) {
        PortfolioContext.requireWritable(ownerId);
        checkAvatarUploadRateLimit(ownerId);
        String mime = validateAvatarImage(bytes, contentType);
        Profile profile = profileOrCreate(ownerId);
        storeAvatarBytes(ownerId, bytes, mime);
        if (userAvatarRepository != null) {
            // Uploaded picture wins; drop any legacy data/external URL.
            profile.setAvatarUrl(null);
            profileRepository.save(profile);
        }
        if (ownerNotificationService != null) {
            ownerNotificationService.audit(ownerId,
                    userRepository.findById(ownerId).map(User::getUsername).orElse("user"),
                    "UPDATE", "ProfileAvatar", profile.getId().toString());
        }
        return toDto(profile, ownerId);
    }

    /** DELETE /api/v1/me/profile/avatar: remove uploaded + legacy avatar. */
    public MeProfileDto deleteAvatar(UUID ownerId) {
        PortfolioContext.requireWritable(ownerId);
        Profile profile = profileOrCreate(ownerId);
        if (userAvatarRepository != null) {
            deleteScopedAvatar(ownerId);
        }
        profile.setAvatarUrl(null);
        return toDto(profileRepository.save(profile), ownerId);
    }

    /**
     * avatarUrl for DTOs: uploaded row -> absolute API URL when
     * SHILP_API_PUBLIC_BASE_URL is configured, else a data URL from the
     * stored bytes; no row -> legacy profile value as-is.
     */
    String resolveAvatarUrl(Profile profile, UUID ownerId, String username) {
        if (userAvatarRepository != null) {
            var row = scopedAvatar(ownerId);
            if (row.isPresent()) {
                if (avatarUrlResolver != null) {
                    String url = avatarUrlResolver.publicAvatarUrl(
                            username, row.get().getUpdatedAt());
                    if (url != null) return url;
                }
                return "data:" + row.get().getContentType() + ";base64,"
                        + java.util.Base64.getEncoder()
                                .encodeToString(row.get().getImageData());
            }
        }
        return profile.getAvatarUrl();
    }

    private void checkAvatarUploadRateLimit(UUID ownerId) {
        Instant cutoff = Instant.now().minus(java.time.Duration.ofMinutes(1));
        var bucket = avatarUploadBuckets.computeIfAbsent(ownerId,
                k -> new java.util.ArrayDeque<>());
        synchronized (bucket) {
            while (!bucket.isEmpty() && bucket.peekFirst().isBefore(cutoff)) {
                bucket.pollFirst();
            }
            if (bucket.size() >= 20) {
                throw new RateLimitExceededException(
                        "Too many avatar uploads. Please wait a minute and try again.", 60);
            }
            bucket.addLast(Instant.now());
        }
    }

    /** http(s) or site-relative URL only; blocks javascript:/data: XSS hrefs. */
    /** VEYRA Phase 2 cover: http(s) URL up to 1000 chars, blank clears.
     *  No data URLs (keeps published snapshots small; upload is avatar-only). */
    static String validateCoverImageUrl(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        if (value.length() > 1000 || !value.matches("https?://[^\\s]+")) {
            throw new BadRequestException(
                    "coverImageUrl must be an http(s) URL of at most 1000 characters");
        }
        return value;
    }

    static String validateHttpUrl(String raw, String field) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        if (value.length() > 500
                || !(value.matches("https?://[^\\s]+")
                        || (value.startsWith("/") && !value.startsWith("//")))) {
            throw new BadRequestException(field + " must be an http(s) URL");
        }
        return value;
    }

    /** Returns the verified mime type or throws BadRequest. */
    static String validateAvatarImage(byte[] bytes, String contentType) {
        if (bytes == null || bytes.length == 0) {
            throw new BadRequestException("Avatar file is empty");
        }
        if (bytes.length > MAX_AVATAR_BYTES) {
            throw new BadRequestException("Avatar image must be at most 2MB");
        }
        String detected = detectImageMime(bytes);
        if (detected == null) {
            throw new BadRequestException(
                    "Avatar must be a JPEG, PNG or WebP image");
        }
        String declared = contentType == null ? ""
                : contentType.split(";")[0].trim().toLowerCase(java.util.Locale.ROOT);
        if (!declared.equals(detected)) {
            throw new BadRequestException("Avatar content type '" + declared
                    + "' does not match the file content (" + detected + ")");
        }
        return detected;
    }

    /** Magic-byte sniffing for jpeg/png/webp; null for anything else. */
    static String detectImageMime(byte[] b) {
        if (b.length >= 3
                && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 8
                && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && (b[4] & 0xFF) == 0x0D && (b[5] & 0xFF) == 0x0A
                && (b[6] & 0xFF) == 0x1A && (b[7] & 0xFF) == 0x0A) {
            return "image/png";
        }
        if (b.length >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private void deleteScopedAvatar(UUID ownerId) {
        if (userAvatarRepository == null) return;
        if (PortfolioContext.forOwner(ownerId) == null) {
            userAvatarRepository.deleteByOwnerId(ownerId);
        } else {
            scopedAvatar(ownerId).ifPresent(userAvatarRepository::delete);
        }
    }

    /** Avatar row for the selected portfolio (legacy null = default). */
    private java.util.Optional<UserAvatar> scopedAvatar(UUID ownerId) {
        if (userAvatarRepository == null) return java.util.Optional.empty();
        if (PortfolioContext.forOwner(ownerId) == null) {
            return userAvatarRepository.findByOwnerId(ownerId);
        }
        return PortfolioContext.filter(ownerId,
                userAvatarRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId))
                .stream().findFirst();
    }

    private Profile profileOrCreate(UUID ownerId) {
        var scope = PortfolioContext.forOwner(ownerId);
        if (scope != null) {
            var scoped = PortfolioContext.filter(ownerId,
                    profileRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId));
            if (!scoped.isEmpty()) return scoped.get(0);
            if (scope.locked()) {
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

    public List<MeProjectDto> listProjects(UUID ownerId) {
        return PortfolioContext.filter(ownerId,
                        projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(ownerId))
                .stream().map(this::toDto).toList();
    }

    public MeProjectDto getProject(UUID ownerId, UUID projectId) {
        return toDto(ownedProject(ownerId, projectId));
    }

    public MeProjectDto createProject(UUID ownerId, MeProjectDto dto) {
        if (dto.getTitle() == null || dto.getTitle().isBlank()) {
            throw new BadRequestException("Project title is required");
        }
        PortfolioContext.requireWritable(ownerId);
        Project project = new Project();
        project.setOwnerId(ownerId);
        PortfolioContext.stamp(ownerId, project);
        project.setTitle(dto.getTitle().trim());
        project.setSlug(uniqueSlug(ownerId, dto.getTitle()));
        project.setShortSummary(dto.getShortSummary() != null ? dto.getShortSummary() : "");
        project.setFullDescription(dto.getFullDescription() != null ? dto.getFullDescription() : "");
        if (dto.getCategory() != null && !dto.getCategory().isBlank()) project.setCategory(dto.getCategory().trim());
        project.setFeaturedImageUrl(validateHttpUrl(dto.getFeaturedImageUrl(), "featuredImageUrl"));
        project.setLiveDemoUrl(validateHttpUrl(dto.getLiveDemoUrl(), "liveDemoUrl"));
        project.setGithubRepoUrl(validateHttpUrl(dto.getGithubRepoUrl(), "githubRepoUrl"));
        // Phase 2: user projects are drafts. Publishing is Phase 4, so a
        // client-supplied status can never put user content on the public site.
        project.setStatus(ProjectStatus.DRAFT);
        project.setFeatured(dto.getFeatured() != null && dto.getFeatured());
        project.setDisplayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0);
        return toDto(projectRepository.save(project));
    }

    public MeProjectDto updateProject(UUID ownerId, UUID projectId, MeProjectDto dto) {
        PortfolioContext.requireWritable(ownerId);
        Project project = ownedProject(ownerId, projectId);
        if (dto.getTitle() != null && !dto.getTitle().isBlank()) project.setTitle(dto.getTitle().trim());
        if (dto.getShortSummary() != null) project.setShortSummary(dto.getShortSummary());
        if (dto.getFullDescription() != null) project.setFullDescription(dto.getFullDescription());
        if (dto.getCategory() != null && !dto.getCategory().isBlank()) project.setCategory(dto.getCategory().trim());
        if (dto.getFeaturedImageUrl() != null) project.setFeaturedImageUrl(validateHttpUrl(dto.getFeaturedImageUrl(), "featuredImageUrl"));
        if (dto.getLiveDemoUrl() != null) project.setLiveDemoUrl(validateHttpUrl(dto.getLiveDemoUrl(), "liveDemoUrl"));
        if (dto.getGithubRepoUrl() != null) project.setGithubRepoUrl(validateHttpUrl(dto.getGithubRepoUrl(), "githubRepoUrl"));
        if (dto.getFeatured() != null) project.setFeatured(dto.getFeatured());
        if (dto.getDisplayOrder() != null) project.setDisplayOrder(dto.getDisplayOrder());
        return toDto(projectRepository.save(project));
    }

    public void deleteProject(UUID ownerId, UUID projectId) {
        PortfolioContext.requireWritable(ownerId);
        Project project = ownedProject(ownerId, projectId);
        project.setDeletedAt(Instant.now());
        projectRepository.save(project);
    }

    private Project ownedProject(UUID ownerId, UUID projectId) {
        return PortfolioContext.requireInScope(ownerId,
                projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(projectId, ownerId)
                        .orElseThrow(() -> new ResourceNotFoundException("Project not found")),
                "Project");
    }

    private String uniqueSlug(UUID ownerId, String title) {
        String base = title.trim().toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (base.isBlank()) base = "project";
        if (base.length() > 120) base = base.substring(0, 120);
        String slug = base;
        int suffix = 2;
        while (projectRepository.existsByOwnerIdAndSlug(ownerId, slug)) {
            slug = base + "-" + suffix++;
        }
        return slug;
    }

    private MeProfileDto toDto(Profile profile, UUID ownerId) {
        MeProfileDto dto = new MeProfileDto();
        dto.setId(profile.getId());
        String username = userRepository.findById(ownerId).map(User::getUsername).orElse(null);
        dto.setUsername(username);
        dto.setFullName(profile.getFullName());
        dto.setHeadline(profile.getHeadline());
        dto.setBio(profile.getBio());
        dto.setAvatarUrl(resolveAvatarUrl(profile, ownerId, username));
        dto.setLocation(profile.getLocation());
        dto.setEmail(profile.getEmail());
        dto.setEmailPublic(profile.isEmailPublic());
        dto.setAvailableForHire(profile.isAvailableForHire());
        dto.setCurrentFocus(profile.getCurrentFocus());
        dto.setResumeUrl(profile.getResumeUrl());
        dto.setCoverImageUrl(profile.getCoverImageUrl());
        dto.setProfileVisibility(profile.getProfileVisibility());
        return dto;
    }

    private MeProjectDto toDto(Project project) {
        MeProjectDto dto = new MeProjectDto();
        dto.setId(project.getId());
        dto.setSlug(project.getSlug());
        dto.setTitle(project.getTitle());
        dto.setShortSummary(project.getShortSummary());
        dto.setFullDescription(project.getFullDescription());
        dto.setCategory(project.getCategory());
        dto.setFeaturedImageUrl(project.getFeaturedImageUrl());
        dto.setLiveDemoUrl(project.getLiveDemoUrl());
        dto.setGithubRepoUrl(project.getGithubRepoUrl());
        dto.setStatus(project.getStatus() != null ? project.getStatus().name() : null);
        dto.setFeatured(project.isFeatured());
        dto.setDisplayOrder(project.getDisplayOrder());
        dto.setCreatedAt(project.getCreatedAt());
        dto.setUpdatedAt(project.getUpdatedAt());
        return dto;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
