package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.AiConfiguration;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface AiConfigurationRepository extends JpaRepository<AiConfiguration, UUID> {
    // Phase 13 owner-scoped; legacy row has owner_id null.
    java.util.Optional<AiConfiguration> findFirstByOwnerIdOrderByCreatedAtAsc(UUID ownerId);
    java.util.List<AiConfiguration> findByOwnerIdOrderByCreatedAtAsc(UUID ownerId);
    default java.util.Optional<AiConfiguration> findByOwnerId(UUID ownerId) {
        return findFirstByOwnerIdOrderByCreatedAtAsc(ownerId);
    }
    /** Legacy platform-owner row; user BYOK rows must never be used as platform config. */
    java.util.Optional<AiConfiguration> findFirstByOwnerIdIsNullOrderByCreatedAtAsc();
}
