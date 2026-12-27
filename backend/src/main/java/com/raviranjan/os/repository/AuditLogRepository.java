package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    Page<AuditLog> findAllByOrderByCreatedAtDesc(Pageable pageable);

    // Phase 13 owner-scoped: own rows by owner id, plus legacy rows whose
    // principal is the username (written before owner_id was populated).
    java.util.List<AuditLog> findByOwnerIdOrPrincipalOrderByCreatedAtDesc(
            java.util.UUID ownerId, String principal, Pageable pageable);
}
