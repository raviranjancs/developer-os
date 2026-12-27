package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Certification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CertificationRepository extends JpaRepository<Certification, UUID> {
    List<Certification> findAllByOrderByIssueDateDesc();
    List<Certification> findByFeaturedTrueOrderByIssueDateDesc();

    // Owner-scoped (Phase 3 /me API)
    List<Certification> findByOwnerIdOrderByDisplayOrderAscIssueDateDesc(UUID ownerId);
    Optional<Certification> findByIdAndOwnerId(UUID id, UUID ownerId);
    long countByOwnerId(UUID ownerId);
    // Legacy platform-owner scope (public site / admin CMS / AI facts)
    List<Certification> findByOwnerIdIsNullOrderByIssueDateDesc();
}
