package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.AnalyticsEvent;
import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.BeaconRequest;
import com.raviranjan.os.dto.analytics.AnalyticsDtos.BeaconResponse;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.exception.RateLimitExceededException;
import com.raviranjan.os.repository.AnalyticsEventRepository;
import com.raviranjan.os.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * VEYRA Phase 5 public analytics beacon
 * ({@code POST /api/v1/public/analytics/beacon}).
 *
 * <p>Privacy by construction: the request's IP address and user agent
 * are never read, hashed, or stored ({@code ip_hash} stays null), and
 * no arbitrary payload is persisted. Only an allow-listed event type,
 * a sanitized page path (query/fragment stripped), an optional
 * referrer origin+path (query stripped), and — when a valid public
 * username is supplied — the owner id are recorded.
 *
 * <p>Abuse control without IPs: a global fixed-window cap
 * ({@code app.analytics.beacon.max-per-minute}, default 600) returns
 * 429 beyond it. Unknown/inactive usernames are accepted=false with
 * nothing stored, so the beacon cannot be used to probe accounts.
 */
@Service
public class AnalyticsBeaconService {

    static final Set<String> ALLOWED_EVENT_TYPES = Set.of(
            "PAGE_VIEW", "PROFILE_VIEW", "PROJECT_VIEW", "ARTICLE_VIEW",
            "POST_VIEW", "RESUME_DOWNLOAD", "CONTACT_CLICK", "LINK_CLICK",
            "SEARCH");

    private final AnalyticsEventRepository analyticsEventRepository;
    private final UserRepository userRepository;

    @Value("${app.analytics.beacon.max-per-minute:600}")
    private int maxPerMinute = 600;

    private long windowStartMillis = 0;
    private int windowCount = 0;

    public AnalyticsBeaconService(AnalyticsEventRepository analyticsEventRepository,
                                  UserRepository userRepository) {
        this.analyticsEventRepository = analyticsEventRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public BeaconResponse record(BeaconRequest request) {
        if (request == null) throw new BadRequestException("Beacon body is required.");
        String eventType = request.eventType() == null ? ""
                : request.eventType().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_EVENT_TYPES.contains(eventType)) {
            throw new BadRequestException("eventType must be one of "
                    + String.join(", ", ALLOWED_EVENT_TYPES.stream().sorted().toList()) + ".");
        }
        String pageSlug = sanitizePageSlug(request.pageSlug());

        UUID ownerId = null;
        if (request.username() != null && !request.username().isBlank()) {
            User owner = userRepository
                    .findByUsernameIgnoreCase(request.username().trim())
                    .filter(User::isActive)
                    .orElse(null);
            if (owner == null) return new BeaconResponse(false);
            ownerId = owner.getId();
        }

        enforceGlobalCap();

        AnalyticsEvent event = new AnalyticsEvent();
        event.setOwnerId(ownerId);
        event.setEventType(eventType);
        event.setPageSlug(pageSlug);
        event.setReferrer(sanitizeReferrer(request.referrer()));
        event.setIpHash(null); // no IP, not even hashed
        event.setCreatedAt(Instant.now());
        analyticsEventRepository.save(event);
        return new BeaconResponse(true);
    }

    /** Path only: must start with '/', query/fragment stripped, capped. */
    static String sanitizePageSlug(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new BadRequestException("pageSlug is required.");
        }
        String slug = raw.trim();
        int cut = slug.length();
        int q = slug.indexOf('?');
        if (q >= 0) cut = Math.min(cut, q);
        int f = slug.indexOf('#');
        if (f >= 0) cut = Math.min(cut, f);
        slug = slug.substring(0, cut);
        if (!slug.startsWith("/") || slug.contains("://")
                || slug.chars().anyMatch(c -> c < 0x20 || c == 0x7f)) {
            throw new BadRequestException("pageSlug must be a site path starting with '/'.");
        }
        return slug.length() > 255 ? slug.substring(0, 255) : slug;
    }

    /** Referrer reduced to scheme://host[:port]/path — no query, no userinfo. */
    static String sanitizeReferrer(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            URI uri = URI.create(raw.trim());
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http")
                    || scheme.equalsIgnoreCase("https")) || uri.getHost() == null) {
                return null;
            }
            StringBuilder out = new StringBuilder()
                    .append(scheme.toLowerCase(Locale.ROOT)).append("://")
                    .append(uri.getHost().toLowerCase(Locale.ROOT));
            if (uri.getPort() > 0) out.append(':').append(uri.getPort());
            if (uri.getPath() != null && !uri.getPath().isBlank()) {
                out.append(uri.getPath());
            }
            String value = out.toString();
            return value.length() > 500 ? value.substring(0, 500) : value;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private synchronized void enforceGlobalCap() {
        long now = System.currentTimeMillis();
        if (now - windowStartMillis >= 60_000) {
            windowStartMillis = now;
            windowCount = 0;
        }
        if (++windowCount > Math.max(1, maxPerMinute)) {
            throw new RateLimitExceededException(
                    "Analytics beacon rate limit exceeded; try again shortly.", 60);
        }
    }
}
