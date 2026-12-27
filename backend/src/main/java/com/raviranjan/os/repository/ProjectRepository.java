package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Project;
import com.raviranjan.os.domain.enums.ProjectStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProjectRepository extends JpaRepository<Project, UUID>, JpaSpecificationExecutor<Project> {

    Optional<Project> findBySlug(String slug);

    Optional<Project> findBySlugAndDeletedAtIsNull(String slug);

    Optional<Project> findByIdAndDeletedAtIsNull(UUID id);

    List<Project> findAllByDeletedAtIsNull();

    Page<Project> findAllByDeletedAtIsNull(Pageable pageable);

    Page<Project> findByStatusAndDeletedAtIsNull(ProjectStatus status, Pageable pageable);

    Page<Project> findByStatusAndFeaturedAndDeletedAtIsNull(ProjectStatus status, boolean featured, Pageable pageable);

    Page<Project> findByFeaturedAndDeletedAtIsNull(boolean featured, Pageable pageable);

    boolean existsBySlugAndDeletedAtIsNull(String slug);

    // Owner-scoped (Phase 2 /me API)
    java.util.List<Project> findByOwnerIdAndDeletedAtIsNullOrderByDisplayOrderAscCreatedAtDesc(UUID ownerId);
    Optional<Project> findByIdAndOwnerIdAndDeletedAtIsNull(UUID id, UUID ownerId);
    boolean existsByOwnerIdAndSlug(UUID ownerId, String slug);

    // Legacy platform-owner scope (public site / admin CMS)
    Optional<Project> findBySlugAndOwnerIdIsNullAndDeletedAtIsNull(String slug);
    java.util.List<Project> findByOwnerIdIsNull();
    Page<Project> findByStatusAndOwnerIdIsNullAndDeletedAtIsNull(ProjectStatus status, Pageable pageable);
    Page<Project> findByStatusAndFeaturedAndOwnerIdIsNullAndDeletedAtIsNull(ProjectStatus status, boolean featured, Pageable pageable);
    Page<Project> findByFeaturedAndOwnerIdIsNullAndDeletedAtIsNull(boolean featured, Pageable pageable);
    Page<Project> findByOwnerIdIsNullAndDeletedAtIsNull(Pageable pageable);
    boolean existsByOwnerIdIsNull();

    long countByOwnerIdAndDeletedAtIsNull(UUID ownerId);
}
