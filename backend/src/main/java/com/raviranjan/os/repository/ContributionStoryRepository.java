package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.ContributionStory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ContributionStoryRepository extends JpaRepository<ContributionStory, UUID> {
    Page<ContributionStory> findAllByOrderByContributionDateDesc(Pageable pageable);

    // Phase 10 owner-scoped (Stories module + public snapshot).
    List<ContributionStory> findByOwnerIdOrderByContributionDateDescCreatedAtDesc(UUID ownerId);

    Optional<ContributionStory> findByIdAndOwnerId(UUID id, UUID ownerId);
    long countByOwnerId(UUID ownerId);

}
