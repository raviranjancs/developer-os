package com.raviranjan.os.service.security;

import com.raviranjan.os.exception.RateLimitExceededException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Phase 23 rate limit for the public per-user contact form
 * ({@code POST /api/v1/public/u/{username}/contact}): at most
 * {@value #DEFAULT_MAX_PER_HOUR} submissions per rolling hour per
 * (client IP, portfolio username), HTTP 429 beyond that.
 *
 * <p>In-memory sliding window (single-instance, like the public
 * portfolio cache and Ask-AI limiter). The IP is used only as the
 * transient bucket key — it is not persisted on the inquiry.
 */
@Component
public class PublicContactRateLimiter {

    static final int DEFAULT_MAX_PER_HOUR = 5;

    private final int maxSubmissions;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Deque<Instant>> buckets = new ConcurrentHashMap<>();

    @Autowired
    public PublicContactRateLimiter(
            @Value("${app.contact.public-rate-limit.max-per-hour:5}") int maxPerHour) {
        this(maxPerHour, Duration.ofHours(1), Clock.systemUTC());
    }

    PublicContactRateLimiter(int maxSubmissions, Duration window, Clock clock) {
        this.maxSubmissions = maxSubmissions;
        this.window = window;
        this.clock = clock;
    }

    /** Record one submission or throw 429 with a retry-after. */
    public void checkAndIncrement(String clientIp, String username) {
        String key = (clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim())
                + "|" + (username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
        Instant now = Instant.now(clock);
        Instant cutoff = now.minus(window);
        Deque<Instant> bucket = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (bucket) {
            while (!bucket.isEmpty() && !bucket.peekFirst().isAfter(cutoff)) {
                bucket.pollFirst();
            }
            if (bucket.size() >= maxSubmissions) {
                long retryAfter = Math.max(1L,
                        Duration.between(now, bucket.peekFirst().plus(window)).getSeconds());
                throw new RateLimitExceededException(
                        "Too many messages to this portfolio. Please try again later.",
                        retryAfter);
            }
            bucket.addLast(now);
        }
        if (buckets.size() > 10_000) {
            buckets.entrySet().removeIf(e -> {
                synchronized (e.getValue()) {
                    return e.getValue().isEmpty()
                            || !e.getValue().peekLast().isAfter(cutoff);
                }
            });
        }
    }
}
