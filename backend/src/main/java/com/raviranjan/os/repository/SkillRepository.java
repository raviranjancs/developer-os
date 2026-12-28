package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Skill;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SkillRepository extends JpaRepository<Skill, UUID> {
    List<Skill> findByCategoryIdOrderByDisplayOrderAsc(UUID categoryId);
    List<Skill> findByFeaturedTrueOrderByDisplayOrderAsc();
    Optional<Skill> findByNameIgnoreCase(String name);
    boolean existsByName(String name);

    // Owner-scoped (Phase 3 /me API)
    List<Skill> findByOwnerIdOrderByDisplayOrderAscNameAsc(UUID ownerId);
    Optional<Skill> findByIdAndOwnerId(UUID id, UUID ownerId);
    long countByOwnerId(UUID ownerId);
    Optional<Skill> findFirstByOwnerIdAndNameIgnoreCaseOrderByCreatedAtAsc(UUID ownerId, String name);
    List<Skill> findByOwnerIdAndNameIgnoreCaseOrderByCreatedAtAsc(UUID ownerId, String name);
    default Optional<Skill> findByOwnerIdAndNameIgnoreCase(UUID ownerId, String name) {
        return findFirstByOwnerIdAndNameIgnoreCaseOrderByCreatedAtAsc(ownerId, name);
    }
    // Legacy platform-owner scope (public site / admin CMS / AI facts)
    List<Skill> findByOwnerIdIsNullOrderByDisplayOrderAscNameAsc();
    Optional<Skill> findByNameIgnoreCaseAndOwnerIdIsNull(String name);
}
