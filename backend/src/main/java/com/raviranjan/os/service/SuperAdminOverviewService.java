package com.raviranjan.os.service;

import com.raviranjan.os.domain.enums.BillingEnums.TransactionStatus;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.domain.enums.UserStatus;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.SuperAdminOverviewDto;
import com.raviranjan.os.repository.AiUsageLogRepository;
import com.raviranjan.os.repository.BillingTransactionRepository;
import com.raviranjan.os.repository.EntitlementRepository;
import com.raviranjan.os.repository.PortfolioRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Platform-wide counts for the super-admin overview (Phase 8). Real rows only. */
@Service
public class SuperAdminOverviewService {

    private final UserRepository userRepository;
    private final PortfolioRepository portfolioRepository;
    private final BillingTransactionRepository transactionRepository;
    private final EntitlementRepository entitlementRepository;
    private final AiUsageLogRepository aiUsageLogRepository;

    public SuperAdminOverviewService(UserRepository userRepository,
                                     PortfolioRepository portfolioRepository,
                                     BillingTransactionRepository transactionRepository,
                                     EntitlementRepository entitlementRepository,
                                     AiUsageLogRepository aiUsageLogRepository) {
        this.userRepository = userRepository;
        this.portfolioRepository = portfolioRepository;
        this.transactionRepository = transactionRepository;
        this.entitlementRepository = entitlementRepository;
        this.aiUsageLogRepository = aiUsageLogRepository;
    }

    @Transactional(readOnly = true)
    public SuperAdminOverviewDto overview() {
        return new SuperAdminOverviewDto(
                userRepository.count(),
                userRepository.countByStatus(UserStatus.ACTIVE),
                portfolioRepository.countByStatus(PortfolioStatus.PUBLISHED),
                transactionRepository.count(),
                transactionRepository.countByStatus(TransactionStatus.PAID),
                entitlementRepository.count(),
                aiUsageLogRepository.countByCreatedAtGreaterThanEqual(
                        Instant.now().minus(30, ChronoUnit.DAYS)));
    }
}
