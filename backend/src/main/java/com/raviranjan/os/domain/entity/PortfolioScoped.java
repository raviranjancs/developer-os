package com.raviranjan.os.domain.entity;

import java.util.UUID;

/**
 * VEYRA Phase 4: content row owned by one portfolio. {@code portfolioId}
 * is nullable for legacy rows written before V23; a null value belongs
 * to the owner's default portfolio (see PortfolioContext matching).
 */
public interface PortfolioScoped {
    UUID getPortfolioId();
    void setPortfolioId(UUID portfolioId);
}
