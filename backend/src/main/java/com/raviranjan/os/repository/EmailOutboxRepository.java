package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.EmailOutbox;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailOutboxRepository extends JpaRepository<EmailOutbox, UUID> {
    Optional<EmailOutbox> findByDedupeKey(String dedupeKey);

    /** Due rows oldest-first; FAILED rows are retried until max attempts. */
    @Query("""
            select e from EmailOutbox e
            where e.status in :statuses
              and (e.nextAttemptAt is null or e.nextAttemptAt <= :now)
            order by e.createdAt asc
            """)
    List<EmailOutbox> findDue(@Param("statuses") Collection<EmailOutbox.Status> statuses,
                              @Param("now") Instant now, Pageable pageable);

    long countByStatus(EmailOutbox.Status status);
}
