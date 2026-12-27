package com.raviranjan.os.service.billing;

import java.util.Map;

/**
 * Which payment provider is active (Phase 6). {@code selected} is the
 * checkout provider (null = payments not configured); {@code byKey}
 * resolves webhook endpoints, which additionally require the provider
 * to be configured (sandbox disabled in prod, missing secrets, etc.).
 */
public class BillingProviderRegistry {

    private final PaymentProvider selected;
    private final Map<String, PaymentProvider> byKey;

    public BillingProviderRegistry(PaymentProvider selected,
                                   Map<String, PaymentProvider> byKey) {
        this.selected = selected;
        this.byKey = byKey == null ? Map.of() : Map.copyOf(byKey);
    }

    /** Checkout provider, or null when payments are not configured. */
    public PaymentProvider selected() {
        return selected;
    }

    public boolean providerConfigured() {
        return selected != null && selected.isConfigured();
    }

    public String providerKey() {
        return selected == null ? null : selected.providerKey();
    }

    public boolean sandboxActive() {
        return selected != null && selected.isSandbox() && selected.isConfigured();
    }

    /** Provider for a webhook path segment; null if unknown/unconfigured. */
    public PaymentProvider webhookProvider(String key) {
        if (key == null) {
            return null;
        }
        PaymentProvider provider = byKey.get(key.trim().toLowerCase());
        return provider != null && provider.isConfigured() ? provider : null;
    }

    public boolean isKnownProvider(String key) {
        return key != null && byKey.containsKey(key.trim().toLowerCase());
    }
}
