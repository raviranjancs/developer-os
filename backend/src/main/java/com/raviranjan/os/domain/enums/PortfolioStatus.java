package com.raviranjan.os.domain.enums;

/**
 * Publication state of a user's Showcase portfolio (Phase 4).
 * LOCKED (Phase 4 multi-portfolio): content is preserved and readable
 * by the owner, but editing/publishing and the public page are blocked
 * until the plan again covers this portfolio (downgrade reconciliation).
 * The pre-lock publication state is kept in Portfolio.statusBeforeLock
 * so re-upgrade restores DRAFT/PUBLISHED exactly.
 */
public enum PortfolioStatus {
    DRAFT,
    PUBLISHED,
    LOCKED
}
