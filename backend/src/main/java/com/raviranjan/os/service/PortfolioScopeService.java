package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Portfolio;
import com.raviranjan.os.domain.enums.PortfolioStatus;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.ResourceNotFoundException;
import com.raviranjan.os.repository.PortfolioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * VEYRA Phase 4 portfolio resolution + entitlement reconciliation.
 *
 * <p>Free = 1 portfolio, Premium = 5 (non-deleted rows). When the plan
 * shrinks (downgrade/expiry/refund) portfolios beyond the limit become
 * LOCKED — earliest-created (default first) keep working, content is
 * preserved, public page hidden, edits/publish blocked — and unlock
 * automatically when the plan covers them again. Reconciliation runs
 * from billing entitlement changes and defensively on portfolio
 * create/publish/list and content-scope resolution, so a missed
 * webhook can never leave extras editable or a paid portfolio locked.
 */
@Service
@Transactional
public class PortfolioScopeService {

    /** Aliases of the central limits (EntitlementService owns the rule). */
    public static final int FREE_LIMIT = EntitlementService.FREE_PORTFOLIO_LIMIT;
    public static final int PREMIUM_LIMIT = EntitlementService.PREMIUM_PORTFOLIO_LIMIT;

    private final PortfolioRepository portfolioRepository;
    private final Predicate<UUID> premium;
    /** Central entitlement rules; null in predicate-only test wiring. */
    private final EntitlementService entitlementService;

    @Autowired
    public PortfolioScopeService(PortfolioRepository portfolioRepository,
                                 EntitlementService entitlementService) {
        this.portfolioRepository = portfolioRepository;
        this.entitlementService = entitlementService;
        this.premium = entitlementService::isPremium;
    }

    /** Test / PortfolioService fallback wiring. */
    public PortfolioScopeService(PortfolioRepository portfolioRepository,
                                 Predicate<UUID> premium) {
        this.portfolioRepository = portfolioRepository;
        this.entitlementService = null;
        this.premium = premium;
    }

    public int limitFor(UUID ownerId) {
        return entitlementService != null
                ? entitlementService.portfolioLimit(ownerId)
                : premium.test(ownerId) ? PREMIUM_LIMIT : FREE_LIMIT;
    }

    public boolean isPremium(UUID ownerId) { return premium.test(ownerId); }

    /** Live (non-deleted) portfolios, default first then earliest. */
    public List<Portfolio> livePortfolios(UUID ownerId) {
        List<Portfolio> all = portfolioRepository
                .findByOwnerIdOrderByIsDefaultDescCreatedAtAsc(ownerId);
        if (all == null || all.isEmpty()) {
            // Legacy single-portfolio query fallback (also keeps older
            // unit-test mocks that stub only findFirst... working).
            return portfolioRepository
                    .findFirstByOwnerIdOrderByIsDefaultDescCreatedAtAsc(ownerId)
                    .filter(p -> !p.isDeleted()).map(List::of).orElse(List.of());
        }
        return all.stream().filter(p -> !p.isDeleted()).toList();
    }

    public Portfolio defaultPortfolio(UUID ownerId) {
        List<Portfolio> live = livePortfolios(ownerId);
        return live.stream().filter(Portfolio::isDefault).findFirst()
                .orElse(live.isEmpty() ? null : live.get(0));
    }

    /** Create/backfill the default portfolio row when missing. */
    public Portfolio ensureDefaultPortfolio(UUID ownerId) {
        Portfolio portfolio = defaultPortfolio(ownerId);
        if (portfolio == null) {
            portfolio = new Portfolio();
            portfolio.setOwnerId(ownerId);
        }
        boolean dirty = portfolio.getId() == null;
        if (!portfolio.isDefault()) { portfolio.setDefault(true); dirty = true; }
        if (portfolio.getSlug() == null || portfolio.getSlug().isBlank()) {
            portfolio.setSlug(PortfolioService.DEFAULT_SLUG); dirty = true;
        }
        if (portfolio.getName() == null || portfolio.getName().isBlank()) {
            portfolio.setName("Main portfolio"); dirty = true;
        }
        if (portfolio.getStatus() == null) { portfolio.setStatus(PortfolioStatus.DRAFT); dirty = true; }
        return dirty ? portfolioRepository.save(portfolio) : portfolio;
    }

    /** Owned live portfolio or 404 (cross-user / deleted / unknown). */
    public Portfolio requireOwned(UUID ownerId, UUID portfolioId) {
        if (portfolioId == null) throw new ResourceNotFoundException("Portfolio not found");
        Portfolio portfolio = portfolioRepository.findByIdAndOwnerId(portfolioId, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Portfolio not found"));
        if (portfolio.isDeleted()) throw new ResourceNotFoundException("Portfolio not found");
        return portfolio;
    }

    /**
     * Resolve the X-Portfolio-Id header (null/blank = default) into a
     * scope after reconciling locks with the current plan. A malformed
     * UUID is a 400; another user's id is a plain 404.
     */
    public PortfolioContext.Scope resolve(UUID ownerId, String headerValue, boolean write) {
        reconcile(ownerId);
        Portfolio portfolio;
        if (headerValue == null || headerValue.isBlank()) {
            portfolio = write ? ensureDefaultPortfolio(ownerId) : defaultPortfolio(ownerId);
            if (portfolio == null) {
                // No portfolio row yet: legacy null-portfolio content is
                // the (implicit) default portfolio.
                return new PortfolioContext.Scope(ownerId, null, true, false);
            }
        } else {
            UUID id;
            try {
                id = UUID.fromString(headerValue.trim());
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("X-Portfolio-Id must be a portfolio UUID.");
            }
            portfolio = requireOwned(ownerId, id);
        }
        return new PortfolioContext.Scope(ownerId, portfolio.getId(),
                portfolio.isDefault() || portfolio.equals(defaultPortfolio(ownerId)),
                portfolio.isLocked());
    }

    /**
     * Lock extras beyond the plan limit / unlock covered portfolios.
     * Keep order: default first, then earliest created. Idempotent.
     *
     * @return number of portfolios whose lock state changed
     */
    public int reconcile(UUID ownerId) {
        if (ownerId == null) return 0;
        List<Portfolio> live = new java.util.ArrayList<>(livePortfolios(ownerId));
        live.sort(Comparator.comparing(Portfolio::isDefault).reversed()
                .thenComparing(p -> p.getCreatedAt() == null ? Instant.EPOCH : p.getCreatedAt())
                .thenComparing(p -> p.getId() == null ? "" : p.getId().toString()));
        int limit = limitFor(ownerId);
        int changed = 0;
        for (int i = 0; i < live.size(); i++) {
            Portfolio p = live.get(i);
            boolean covered = i < limit;
            if (!covered && !p.isLocked()) {
                p.setStatusBeforeLock(p.getStatus() == null ? PortfolioStatus.DRAFT : p.getStatus());
                p.setStatus(PortfolioStatus.LOCKED);
                p.bumpContentVersion();
                portfolioRepository.save(p);
                changed++;
            } else if (covered && p.isLocked()) {
                PortfolioStatus restore = p.getStatusBeforeLock();
                p.setStatus(restore == null || restore == PortfolioStatus.LOCKED
                        ? PortfolioStatus.DRAFT : restore);
                p.setStatusBeforeLock(null);
                p.bumpContentVersion();
                portfolioRepository.save(p);
                changed++;
            }
        }
        return changed;
    }
}
