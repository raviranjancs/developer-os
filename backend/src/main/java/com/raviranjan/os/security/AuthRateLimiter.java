package com.raviranjan.os.security;

import com.raviranjan.os.exception.RateLimitExceededException;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory sliding-window rate limiter for auth endpoints (same pattern as
 * the existing contact/login limiters; Bucket4j is declared in the pom
 * properties but no dependency is present). Move to Redis before running
 * more than one instance.
 */
@Component
public class AuthRateLimiter {
    private final Map<String, Deque<Long>> windows = new ConcurrentHashMap<>();

    public void checkAndRecord(String key, int maxRequests, long windowSeconds) {
        long now = System.currentTimeMillis();
        long windowMs = windowSeconds * 1000L;
        Deque<Long> deque = windows.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (deque) {
            while (!deque.isEmpty() && now - deque.peekFirst() >= windowMs) {
                deque.pollFirst();
            }
            if (deque.size() >= maxRequests) {
                long retryAfter = Math.max(1L, (windowMs - (now - deque.peekFirst())) / 1000L);
                throw new RateLimitExceededException("Too many requests. Please try again later.", retryAfter);
            }
            deque.addLast(now);
        }
    }

    void clear() { windows.clear(); }
}
