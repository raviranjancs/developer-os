package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Experience;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ExperienceRepository extends JpaRepository<Experience, UUID> {
    List<Experience> findAllByOrderByStartDateDesc();

    // Owner-scoped (Phase 3 /me API)
    List<Experience> findByOwnerIdOrderByDisplayOrderAscStartDateDesc(UUID ownerId);
    Optional<Experience> findByIdAndOwnerId(UUID id, UUID ownerId);
    long countByOwnerId(UUID ownerId);
    // Legacy platform-owner scope (public site / admin CMS / AI facts)
    List<Experience> findByOwnerIdIsNullOrderByStartDateDesc();
}
