package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Subscription;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface SubscriptionRepository extends JpaRepository<Subscription, UUID> {
    List<Subscription> findByUserIdOrderByCreatedAtDesc(UUID userId);
    Optional<Subscription> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);
    Optional<Subscription> findFirstByProviderAndProviderSubscriptionIdOrderByCreatedAtDesc(String provider, String providerSubscriptionId);
    List<Subscription> findTop100ByOrderByCreatedAtDesc();
}
