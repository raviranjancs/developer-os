package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.IntegrationStatsCache;
import com.raviranjan.os.domain.enums.ProviderType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Phase 23 owner-scoped integration stats cache (one row per owner+provider). */
@Repository
public interface IntegrationStatsCacheRepository
        extends JpaRepository<IntegrationStatsCache, UUID> {

    Optional<IntegrationStatsCache> findByOwnerIdAndProvider(UUID ownerId, ProviderType provider);

    List<IntegrationStatsCache> findByOwnerId(UUID ownerId);

    void deleteByOwnerIdAndProvider(UUID ownerId, ProviderType provider);
}
