package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Achievement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AchievementRepository extends JpaRepository<Achievement, UUID> {
    List<Achievement> findAllByOrderByDateDesc();
    List<Achievement> findByFeaturedTrueOrderByDateDesc();

    // Owner-scoped (Phase 3 /me API)
    List<Achievement> findByOwnerIdOrderByDisplayOrderAscDateDesc(UUID ownerId);
    Optional<Achievement> findByIdAndOwnerId(UUID id, UUID ownerId);
    long countByOwnerId(UUID ownerId);
    // Legacy platform-owner scope (public site / admin CMS / AI facts)
    List<Achievement> findByOwnerIdIsNullOrderByDateDesc();
}
