package com.raviranjan.os.service.impl;

import com.raviranjan.os.service.AuthMailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * DEV-ONLY mail implementation: no email is actually sent. It logs that a
 * token was issued (recipient domain only). Set
 * app.auth.mail.log-tokens=true in local dev to also log the raw token so
 * the flow can be tested end to end; never enable that in production.
 * Replace with a Resend-backed implementation in Phase 3.
 */
@Service
public class LogAuthMailService implements AuthMailService {
    private static final Logger log = LoggerFactory.getLogger(LogAuthMailService.class);
    private final boolean logTokens;

    public LogAuthMailService(@Value("${app.auth.mail.log-tokens:false}") boolean logTokens) {
        this.logTokens = logTokens;
    }

    @Override
    public void sendEmailVerification(String email, String rawToken) {
        log.warn("[auth-mail:DEV] Email verification token issued for domain {} (no email sent; "
                + "configure a real provider before launch)", domainOf(email));
        if (logTokens) log.warn("[auth-mail:DEV] verification token (dev only): {}", rawToken);
    }

    @Override
    public void sendPasswordReset(String email, String rawToken) {
        log.warn("[auth-mail:DEV] Password reset token issued for domain {} (no email sent; "
                + "configure a real provider before launch)", domainOf(email));
        if (logTokens) log.warn("[auth-mail:DEV] reset token (dev only): {}", rawToken);
    }

    private String domainOf(String email) {
        if (email == null) return "unknown";
        int at = email.lastIndexOf('@');
        return at >= 0 ? email.substring(at + 1) : "unknown";
    }
}
