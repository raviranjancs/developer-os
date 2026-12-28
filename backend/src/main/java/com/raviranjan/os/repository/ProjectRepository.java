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

    /**
     * VEYRA Phase 5 public project search: PUBLISHED, non-deleted,
     * owner ACTIVE with no PRIVATE profile (legacy owner-null rows
     * included, matching the legacy public project API).
     */
    @org.springframework.data.jpa.repository.Query(value = """
            select pr from Project pr
            where pr.status = :status and pr.deletedAt is null
              and (pr.ownerId is null
                   or (exists (select u.id from User u
                               where u.id = pr.ownerId and u.status = :active
                                 and u.deletedAt is null)
                       and not exists (select pf.id from Profile pf
                                       where pf.ownerId = pr.ownerId
                                         and pf.profileVisibility = :privateVisibility)))
              and (lower(pr.title) like :pattern escape '!'
                   or lower(pr.slug) like :pattern escape '!'
                   or lower(pr.shortSummary) like :pattern escape '!'
                   or lower(pr.fullDescription) like :pattern escape '!'
                   or lower(coalesce(pr.category, '')) like :pattern escape '!')
            order by case when lower(pr.title) = :exact or lower(pr.slug) = :exact then 0
                          when lower(pr.title) like :prefix escape '!'
                               or lower(pr.slug) like :prefix escape '!' then 1
                          else 2 end,
                     pr.createdAt desc, pr.id desc
            """,
            countQuery = """
            select count(pr) from Project pr
            where pr.status = :status and pr.deletedAt is null
              and (pr.ownerId is null
                   or (exists (select u.id from User u
                               where u.id = pr.ownerId and u.status = :active
                                 and u.deletedAt is null)
                       and not exists (select pf.id from Profile pf
                                       where pf.ownerId = pr.ownerId
                                         and pf.profileVisibility = :privateVisibility)))
              and (lower(pr.title) like :pattern escape '!'
                   or lower(pr.slug) like :pattern escape '!'
                   or lower(pr.shortSummary) like :pattern escape '!'
                   or lower(pr.fullDescription) like :pattern escape '!'
                   or lower(coalesce(pr.category, '')) like :pattern escape '!')
            """)
    Page<Project> searchPublicProjects(
            @org.springframework.data.repository.query.Param("pattern") String pattern,
            @org.springframework.data.repository.query.Param("prefix") String prefix,
            @org.springframework.data.repository.query.Param("exact") String exact,
            @org.springframework.data.repository.query.Param("status") ProjectStatus status,
            @org.springframework.data.repository.query.Param("active")
                    com.raviranjan.os.domain.enums.UserStatus active,
            @org.springframework.data.repository.query.Param("privateVisibility")
                    com.raviranjan.os.domain.enums.ProfileVisibility privateVisibility,
            Pageable pageable);
}
