package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.WebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface WebhookEventRepository extends JpaRepository<WebhookEvent, UUID> {
    boolean existsByProviderAndEventId(String provider, String eventId);
    Optional<WebhookEvent> findByProviderAndEventId(String provider, String eventId);
}
