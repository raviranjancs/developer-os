package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.IntegrationAccount;
import com.raviranjan.os.domain.enums.ProviderType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IntegrationAccountRepository extends JpaRepository<IntegrationAccount, UUID> {
    Optional<IntegrationAccount> findByProvider(ProviderType provider);

    // Phase 10 owner-scoped (Integrations module + public snapshot).
    // One row per (owner, provider); see V16 for the per-owner unique index
    // replacing the legacy global provider uniqueness.
    List<IntegrationAccount> findByOwnerIdOrderByProviderAsc(UUID ownerId);

    Optional<IntegrationAccount> findByOwnerIdAndProvider(UUID ownerId, ProviderType provider);

    List<IntegrationAccount> findByOwnerIdAndEnabledTrueOrderByProviderAsc(UUID ownerId);
}
