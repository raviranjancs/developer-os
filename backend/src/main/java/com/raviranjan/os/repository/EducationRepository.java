package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Education;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EducationRepository extends JpaRepository<Education, UUID> {
    List<Education> findAllByOrderByStartDateDesc();

    // Owner-scoped (Phase 3 /me API)
    List<Education> findByOwnerIdOrderByDisplayOrderAscStartDateDesc(UUID ownerId);
    Optional<Education> findByIdAndOwnerId(UUID id, UUID ownerId);
    long countByOwnerId(UUID ownerId);
    // Legacy platform-owner scope (public site / admin CMS / AI facts)
    List<Education> findByOwnerIdIsNullOrderByStartDateDesc();
}
