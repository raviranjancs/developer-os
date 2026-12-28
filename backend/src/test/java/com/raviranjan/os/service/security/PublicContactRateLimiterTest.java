package com.raviranjan.os.service.security;

import com.raviranjan.os.dto.crm.ContactInquiryRequest;
import com.raviranjan.os.exception.RateLimitExceededException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;

/** Phase 23 public contact: 5/hour per (IP, username) + company sanitizing. */
class PublicContactRateLimiterTest {

    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-28T00:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void fivePerHourPerIpAndUsernameThen429() {
        MutableClock clock = new MutableClock();
        var limiter = new PublicContactRateLimiter(5, Duration.ofHours(1), clock);
        for (int i = 0; i < 5; i++) {
            limiter.checkAndIncrement("203.0.113.9", "alice");
        }
        RateLimitExceededException e = assertThrows(RateLimitExceededException.class,
                () -> limiter.checkAndIncrement("203.0.113.9", "alice"));
        assertTrue(e.getRetryAfterSeconds() > 0);

        // Different portfolio or different IP is a different bucket.
        limiter.checkAndIncrement("203.0.113.9", "bob");
        limiter.checkAndIncrement("203.0.113.10", "alice");

        // Window slides: after an hour the bucket frees up.
        clock.now = clock.now.plus(Duration.ofHours(1)).plusSeconds(1);
        limiter.checkAndIncrement("203.0.113.9", "alice");
    }

    @Test
    void companyIsSanitizedAndOptional() {
        ContactValidator validator = new ContactValidator();
        ContactInquiryRequest request = new ContactInquiryRequest();
        request.setName("Recruiter Rita");
        request.setEmail("rita@example.com");
        request.setCompany("  Acme <b>Labs</b>   Pvt Ltd ");
        request.setMessage("Hello, we would like to talk about a role.");
        assertEquals("Acme b Labs /b Pvt Ltd",
                validator.validateAndNormalize(request).sanitizedCompany());

        request.setCompany("   ");
        assertNull(validator.validateAndNormalize(request).sanitizedCompany(),
                "blank company is stored as absent");
        request.setCompany(null);
        assertNull(validator.validateAndNormalize(request).sanitizedCompany());
    }
}
