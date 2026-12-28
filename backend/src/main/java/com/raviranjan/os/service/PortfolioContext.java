package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.PortfolioScoped;
import com.raviranjan.os.exception.PortfolioLimitException;
import com.raviranjan.os.exception.ResourceNotFoundException;

import java.util.List;
import java.util.UUID;

/**
 * Request-scoped portfolio selection for /api/v1/me content APIs
 * (VEYRA Phase 4). The {@code X-Portfolio-Id} header selects a
 * portfolio; absent means the owner's default portfolio. The
 * interceptor resolves and validates ownership (cross-user id = 404)
 * before any controller runs and clears the context afterwards.
 *
 * <p>Matching rule for a content row: it belongs to the selected
 * portfolio when {@code portfolio_id} equals it, or when
 * {@code portfolio_id IS NULL} and the selected portfolio is the
 * default (legacy rows pre-V23 backfill). When no context is set
 * (internal/public code paths and legacy unit tests) rows are
 * unscoped, preserving pre-Phase-4 behaviour; HTTP content requests
 * always carry a context.
 */
public final class PortfolioContext {

    public record Scope(UUID ownerId, UUID portfolioId, boolean isDefault, boolean locked) {}

    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private PortfolioContext() {}

    public static void set(Scope scope) { CURRENT.set(scope); }
    public static Scope get() { return CURRENT.get(); }
    public static void clear() { CURRENT.remove(); }

    /** Scope for this owner, or null when unset / set for someone else. */
    public static Scope forOwner(UUID ownerId) {
        Scope scope = CURRENT.get();
        return scope != null && ownerId != null && ownerId.equals(scope.ownerId()) ? scope : null;
    }

    public static boolean matches(UUID ownerId, PortfolioScoped row) {
        Scope scope = forOwner(ownerId);
        if (scope == null || row == null) return true;
        return matches(scope, row.getPortfolioId());
    }

    public static boolean matches(Scope scope, UUID rowPortfolioId) {
        if (rowPortfolioId != null) return rowPortfolioId.equals(scope.portfolioId());
        // Legacy null row: belongs to the default portfolio only.
        return scope.isDefault();
    }

    public static <T extends PortfolioScoped> List<T> filter(UUID ownerId, List<T> rows) {
        Scope scope = forOwner(ownerId);
        if (scope == null) return rows;
        return rows.stream().filter(r -> matches(scope, r.getPortfolioId())).toList();
    }

    /** 404 when the row is not in the selected portfolio (isolation). */
    public static <T extends PortfolioScoped> T requireInScope(UUID ownerId, T row, String label) {
        if (row != null && !matches(ownerId, row)) {
            throw new ResourceNotFoundException(label + " not found");
        }
        return row;
    }

    /** Stamp a new/legacy row with the selected portfolio id. */
    public static void stamp(UUID ownerId, PortfolioScoped row) {
        Scope scope = forOwner(ownerId);
        if (scope != null && scope.portfolioId() != null && row.getPortfolioId() == null) {
            row.setPortfolioId(scope.portfolioId());
        }
    }

    /** LOCKED portfolios are read-only for the owner (403 PREMIUM_REQUIRED). */
    public static void requireWritable(UUID ownerId) {
        Scope scope = forOwner(ownerId);
        if (scope != null && scope.locked()) {
            throw new PortfolioLimitException(PortfolioLimitException.PREMIUM_CODE,
                    "This portfolio is locked because your plan covers fewer portfolios. "
                            + "Its content is preserved; upgrade to edit or publish it again.");
        }
    }
}
