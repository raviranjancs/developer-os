package com.raviranjan.os.service;

import com.raviranjan.os.domain.enums.ProviderType;

/**
 * Derives the public profile URL for a connected coding-platform account
 * (Phase 10). Shared by the owner integrations API and the public
 * portfolio snapshot so both always agree. Returns null for providers
 * without a public profile page or a blank identifier.
 */
public final class IntegrationProfileUrls {

    private IntegrationProfileUrls() {}

    public static String profileUrl(ProviderType provider, String accountIdentifier) {
        if (provider == null || accountIdentifier == null || accountIdentifier.isBlank()) {
            return null;
        }
        String id = accountIdentifier.trim();
        return switch (provider) {
            case GITHUB -> "https://github.com/" + id;
            case LEETCODE -> "https://leetcode.com/u/" + id;
            case GFG -> "https://www.geeksforgeeks.org/user/" + id;
            default -> null;
        };
    }

    /** Providers a platform user may connect from the dashboard. */
    public static boolean isUserConnectable(ProviderType provider) {
        return provider == ProviderType.GITHUB
                || provider == ProviderType.LEETCODE
                || provider == ProviderType.GFG;
    }
}
