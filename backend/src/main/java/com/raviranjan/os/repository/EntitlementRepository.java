package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Entitlement;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementSource;
import com.raviranjan.os.domain.enums.BillingEnums.EntitlementStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface EntitlementRepository extends JpaRepository<Entitlement, UUID> {
    List<Entitlement> findByUserIdOrderByGrantedAtDesc(UUID userId);
    List<Entitlement> findByUserIdAndTemplateKeyAndStatus(UUID userId, String templateKey, EntitlementStatus status);
    List<Entitlement> findByUserIdAndSourceAndStatus(UUID userId, EntitlementSource source, EntitlementStatus status);
    List<Entitlement> findByTransactionId(UUID transactionId);
    List<Entitlement> findTop100ByOrderByGrantedAtDesc();
}
