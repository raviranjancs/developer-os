package com.raviranjan.os.service;

/**
 * Transactional auth email. The Phase 2 implementation only logs (see
 * LogAuthMailService); a real provider (Resend) is wired in Phase 3.
 * Implementations must never claim delivery they did not perform.
 */
public interface AuthMailService {
    void sendEmailVerification(String email, String rawToken);
    void sendPasswordReset(String email, String rawToken);
}
