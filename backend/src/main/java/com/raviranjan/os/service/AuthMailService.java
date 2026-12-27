package com.raviranjan.os.service;

/**
 * Transactional auth email. AuthMailConfig selects ResendAuthMailService
 * when RESEND_API_KEY + SHILP_MAIL_FROM are configured, otherwise the
 * dev-only LogAuthMailService. Implementations must never claim delivery
 * they did not perform, and must not break the auth flow on failure.
 */
public interface AuthMailService {
    void sendEmailVerification(String email, String rawToken);
    void sendPasswordReset(String email, String rawToken);
}
