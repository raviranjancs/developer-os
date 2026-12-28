package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PortfolioRepository extends JpaRepository<Portfolio, UUID> {
    /** Default portfolio first (Phase 11: a user may have several). */
    Optional<Portfolio> findFirstByOwnerIdOrderByIsDefaultDescCreatedAtAsc(UUID ownerId);
    List<Portfolio> findByOwnerIdOrderByIsDefaultDescCreatedAtAsc(UUID ownerId);
    Optional<Portfolio> findByIdAndOwnerId(UUID id, UUID ownerId);
    Optional<Portfolio> findByOwnerIdAndSlugIgnoreCase(UUID ownerId, String slug);
    boolean existsByOwnerIdAndSlugIgnoreCase(UUID ownerId, String slug);
    long countByOwnerId(UUID ownerId);
    List<Portfolio> findByStatusOrderByPublishedAtDesc(PortfolioStatus status);
    long countByStatus(PortfolioStatus status);
    long countByOwnerIdAndDeletedAtIsNull(UUID ownerId);
}
