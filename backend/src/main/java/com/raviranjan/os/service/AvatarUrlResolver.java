package com.raviranjan.os.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Builds the avatarUrl value returned in profile/snapshot DTOs
 * (Phase 20). The web app renders avatarUrl directly as an
 * {@code <img src>} and only accepts http(s):// or data:image/ values,
 * and the web origin (Vercel) is not the API origin (Render), so a
 * relative /api/... path would not resolve. Therefore:
 *
 * - When SHILP_API_PUBLIC_BASE_URL is set (e.g.
 *   https://developer-os-6v9h.onrender.com), avatarUrl is the absolute
 *   API URL {base}/api/v1/public/u/{username}/avatar?v={updatedEpoch}.
 * - When it is unset, callers fall back to a data URL built from the
 *   stored bytes (works everywhere, larger payload) so uploads never
 *   break just because the env var is missing.
 */
@Component
public class AvatarUrlResolver {

    private final String apiPublicBaseUrl;

    public AvatarUrlResolver(
            @Value("${app.api.public-base-url:}") String apiPublicBaseUrl) {
        String value = apiPublicBaseUrl != null ? apiPublicBaseUrl.trim() : "";
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        // Only an absolute http(s) base is usable as an img src.
        this.apiPublicBaseUrl = value.matches("https?://[^\\s]+") ? value : "";
    }

    public boolean hasPublicBaseUrl() {
        return !apiPublicBaseUrl.isBlank();
    }

    /** Absolute public avatar URL, or null when no base URL is configured. */
    public String publicAvatarUrl(String username, Instant updatedAt) {
        if (!hasPublicBaseUrl() || username == null || username.isBlank()) return null;
        long version = updatedAt != null ? updatedAt.getEpochSecond() : 0;
        return apiPublicBaseUrl + "/api/v1/public/u/" + username + "/avatar?v=" + version;
    }

    /** True for URLs pointing at our own avatar endpoint (echoed back by web). */
    public static boolean isOwnAvatarEndpointUrl(String value) {
        return value != null
                && value.matches("https?://[^\\s]+/api/v1/public/u/[^/\\s]+/avatar(\\?[^\\s]*)?");
    }
}
