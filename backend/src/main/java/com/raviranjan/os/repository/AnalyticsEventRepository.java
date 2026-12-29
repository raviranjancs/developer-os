package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.AnalyticsEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface AnalyticsEventRepository extends JpaRepository<AnalyticsEvent, UUID> {
    long countByCreatedAtAfter(Instant after);

    List<AnalyticsEvent> findByOwnerIdAndEventTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
            UUID ownerId, String eventType, Instant since);

    // Phase 10 business analytics: beacon rows for /b/{slug}.
    List<AnalyticsEvent> findByPageSlugAndEventTypeAndCreatedAtGreaterThanEqualOrderByCreatedAtAsc(
            String pageSlug, String eventType, Instant since);
}
