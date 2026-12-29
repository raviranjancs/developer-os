package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.ResumePreference;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface ResumePreferenceRepository extends JpaRepository<ResumePreference, UUID> {
    Optional<ResumePreference> findByOwnerIdAndPortfolioId(UUID ownerId, UUID portfolioId);

    /** Legacy/default row written before a portfolio row existed. */
    Optional<ResumePreference> findByOwnerIdAndPortfolioIdIsNull(UUID ownerId);
}
