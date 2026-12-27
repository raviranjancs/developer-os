package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.Template;

import java.util.UUID;

/**
 * Whether a user may select/publish a template (Phase 5 gate).
 *
 * <p>Phase 6 (billing) will back this with one-time purchases (permanent)
 * and subscriptions (while active), granted only from server-verified
 * payment webhooks. Entitlement is never derived from client input.
 */
public interface TemplateEntitlementService {

    boolean isEntitled(UUID userId, Template template);
}
