package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Research;
import com.raviranjan.os.domain.enums.ResearchStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ResearchRepository extends JpaRepository<Research, UUID> {
    Optional<Research> findBySlug(String slug);
    Page<Research> findByStatus(ResearchStatus status, Pageable pageable);
    boolean existsBySlug(String slug);
    long countByOwnerId(UUID ownerId);


    // Phase 10 owner-scoped (Research module + public snapshot).
    List<Research> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    Optional<Research> findByIdAndOwnerId(UUID id, UUID ownerId);

    List<Research> findByOwnerIdAndStatusInOrderByCreatedAtDesc(
            UUID ownerId, Collection<ResearchStatus> statuses);

    boolean existsBySlugAndIdNot(String slug, UUID id);
}
