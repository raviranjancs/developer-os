package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.AiUsageLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.UUID;

@Repository
public interface AiUsageLogRepository extends JpaRepository<AiUsageLog, UUID> {

    /** Platform-quota usage: successful generations on the platform key only. */
    long countByUserIdAndByokFalseAndStatusAndCreatedAtGreaterThanEqual(
            UUID userId, String status, Instant since);

    /** Rate limiting: every attempt (platform or BYOK, success or error). */
    long countByUserIdAndCreatedAtGreaterThanEqual(UUID userId, Instant since);

    /** Platform-wide AI calls in a window (super-admin overview). */
    long countByCreatedAtGreaterThanEqual(Instant since);
}
