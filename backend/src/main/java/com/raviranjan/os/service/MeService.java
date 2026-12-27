package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Profile;
import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ProjectStatus;
import com.raviranjan.os.dto.me.MeProfileDto;
import com.raviranjan.os.dto.me.MeProjectDto;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.ProfileRepository;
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

    private final UserRepository userRepository;
    private final ProfileRepository profileRepository;
    private final ProjectRepository projectRepository;

    public MeService(UserRepository userRepository, ProfileRepository profileRepository,
                     ProjectRepository projectRepository) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.projectRepository = projectRepository;
    }

    public MeProfileDto getProfile(UUID ownerId) {
        return toDto(profileOrCreate(ownerId), ownerId);
    }

    public MeProfileDto updateProfile(UUID ownerId, MeProfileDto dto) {
        Profile profile = profileOrCreate(ownerId);
        if (dto.getFullName() != null && !dto.getFullName().isBlank()) profile.setFullName(dto.getFullName().trim());
        if (dto.getHeadline() != null) profile.setHeadline(dto.getHeadline().trim());
        if (dto.getBio() != null) profile.setBio(dto.getBio());
        if (dto.getAvatarUrl() != null) profile.setAvatarUrl(blankToNull(dto.getAvatarUrl()));
        if (dto.getLocation() != null) profile.setLocation(blankToNull(dto.getLocation()));
        if (dto.getEmail() != null) profile.setEmail(blankToNull(dto.getEmail()));
        if (dto.getEmailPublic() != null) profile.setEmailPublic(dto.getEmailPublic());
        if (dto.getAvailableForHire() != null) profile.setAvailableForHire(dto.getAvailableForHire());
        if (dto.getCurrentFocus() != null) profile.setCurrentFocus(blankToNull(dto.getCurrentFocus()));
        if (dto.getResumeUrl() != null) profile.setResumeUrl(blankToNull(dto.getResumeUrl()));
        return toDto(profileRepository.save(profile), ownerId);
    }

    private Profile profileOrCreate(UUID ownerId) {
        return profileRepository.findByOwnerId(ownerId).orElseGet(() -> {
            User user = userRepository.findById(ownerId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found"));
            Profile profile = new Profile();
            profile.setOwnerId(ownerId);
            profile.setFullName(user.getDisplayName() != null ? user.getDisplayName() : user.getUsername());
            profile.setHeadline("");
            profile.setBio("");
            return profileRepository.save(profile);
        });
    }

    public List<MeProjectDto> listProjects(UUID ownerId) {
        return projectRepository.findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(ownerId)
                .stream().map(this::toDto).toList();
    }

    public MeProjectDto getProject(UUID ownerId, UUID projectId) {
        return toDto(ownedProject(ownerId, projectId));
    }

    public MeProjectDto createProject(UUID ownerId, MeProjectDto dto) {
        if (dto.getTitle() == null || dto.getTitle().isBlank()) {
            throw new BadRequestException("Project title is required");
        }
        Project project = new Project();
        project.setOwnerId(ownerId);
        project.setTitle(dto.getTitle().trim());
        project.setSlug(uniqueSlug(ownerId, dto.getTitle()));
        project.setShortSummary(dto.getShortSummary() != null ? dto.getShortSummary() : "");
        project.setFullDescription(dto.getFullDescription() != null ? dto.getFullDescription() : "");
        if (dto.getCategory() != null && !dto.getCategory().isBlank()) project.setCategory(dto.getCategory().trim());
        project.setFeaturedImageUrl(blankToNull(dto.getFeaturedImageUrl()));
        project.setLiveDemoUrl(blankToNull(dto.getLiveDemoUrl()));
        project.setGithubRepoUrl(blankToNull(dto.getGithubRepoUrl()));
        // Phase 2: user projects are drafts. Publishing is Phase 4, so a
        // client-supplied status can never put user content on the public site.
        project.setStatus(ProjectStatus.DRAFT);
        project.setFeatured(dto.getFeatured() != null && dto.getFeatured());
        project.setDisplayOrder(dto.getDisplayOrder() != null ? dto.getDisplayOrder() : 0);
        return toDto(projectRepository.save(project));
    }

    public MeProjectDto updateProject(UUID ownerId, UUID projectId, MeProjectDto dto) {
        Project project = ownedProject(ownerId, projectId);
        if (dto.getTitle() != null && !dto.getTitle().isBlank()) project.setTitle(dto.getTitle().trim());
        if (dto.getShortSummary() != null) project.setShortSummary(dto.getShortSummary());
        if (dto.getFullDescription() != null) project.setFullDescription(dto.getFullDescription());
        if (dto.getCategory() != null && !dto.getCategory().isBlank()) project.setCategory(dto.getCategory().trim());
        if (dto.getFeaturedImageUrl() != null) project.setFeaturedImageUrl(blankToNull(dto.getFeaturedImageUrl()));
        if (dto.getLiveDemoUrl() != null) project.setLiveDemoUrl(blankToNull(dto.getLiveDemoUrl()));
        if (dto.getGithubRepoUrl() != null) project.setGithubRepoUrl(blankToNull(dto.getGithubRepoUrl()));
        if (dto.getFeatured() != null) project.setFeatured(dto.getFeatured());
        if (dto.getDisplayOrder() != null) project.setDisplayOrder(dto.getDisplayOrder());
        return toDto(projectRepository.save(project));
    }

    public void deleteProject(UUID ownerId, UUID projectId) {
        Project project = ownedProject(ownerId, projectId);
        project.setDeletedAt(Instant.now());
        projectRepository.save(project);
    }

    private Project ownedProject(UUID ownerId, UUID projectId) {
        return projectRepository.findByIdAndOwnerIdAndDeletedAtIsNull(projectId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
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
        dto.setUsername(userRepository.findById(ownerId).map(User::getUsername).orElse(null));
        dto.setFullName(profile.getFullName());
        dto.setHeadline(profile.getHeadline());
        dto.setBio(profile.getBio());
        dto.setAvatarUrl(profile.getAvatarUrl());
        dto.setLocation(profile.getLocation());
        dto.setEmail(profile.getEmail());
        dto.setEmailPublic(profile.isEmailPublic());
        dto.setAvailableForHire(profile.isAvailableForHire());
        dto.setCurrentFocus(profile.getCurrentFocus());
        dto.setResumeUrl(profile.getResumeUrl());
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
