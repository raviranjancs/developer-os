package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.BillingTransaction;
import com.raviranjan.os.domain.enums.BillingEnums.TransactionStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface BillingTransactionRepository extends JpaRepository<BillingTransaction, UUID> {
    Optional<BillingTransaction> findByIdempotencyKey(String idempotencyKey);
    Optional<BillingTransaction> findFirstByProviderAndProviderOrderIdOrderByCreatedAtDesc(String provider, String providerOrderId);
    Optional<BillingTransaction> findFirstByProviderAndProviderPaymentIdOrderByCreatedAtDesc(String provider, String providerPaymentId);
    Optional<BillingTransaction> findFirstByProviderAndProviderSubscriptionIdOrderByCreatedAtDesc(String provider, String providerSubscriptionId);
    List<BillingTransaction> findTop20ByUserIdOrderByCreatedAtDesc(UUID userId);
    List<BillingTransaction> findTop100ByOrderByCreatedAtDesc();
    long countByStatus(TransactionStatus status);
}
