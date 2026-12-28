package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.SkillCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SkillCategoryRepository extends JpaRepository<SkillCategory, UUID> {
    List<SkillCategory> findAllByOrderByDisplayOrderAsc();
    List<SkillCategory> findByOwnerIdOrderByDisplayOrderAscCreatedAtAsc(UUID ownerId);
    Optional<SkillCategory> findBySlug(String slug);
    boolean existsBySlug(String slug);

    // Owner-scoped (Phase 3 /me API): a user's categories are their own rows.
    Optional<SkillCategory> findFirstByOwnerIdAndNameIgnoreCaseOrderByCreatedAtAsc(UUID ownerId, String name);
    List<SkillCategory> findByOwnerIdAndNameIgnoreCaseOrderByCreatedAtAsc(UUID ownerId, String name);
    default Optional<SkillCategory> findByOwnerIdAndNameIgnoreCase(UUID ownerId, String name) {
        return findFirstByOwnerIdAndNameIgnoreCaseOrderByCreatedAtAsc(ownerId, name);
    }
    // Legacy platform-owner scope (public site / admin CMS)
    List<SkillCategory> findByOwnerIdIsNullOrderByDisplayOrderAsc();
}
