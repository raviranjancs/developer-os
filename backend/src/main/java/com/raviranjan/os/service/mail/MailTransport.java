package com.raviranjan.os.service.mail;

/**
 * Outbound mail transport for the email outbox (Phase 5).
 * {@link #isConfigured()} must be honest: when false, the outbox
 * dispatcher sends nothing and queued rows stay PENDING.
 */
public interface MailTransport {

    boolean isConfigured();

    /**
     * Send one message. Implementations throw on failure (the outbox
     * records the error and retries with backoff); they must never
     * log the recipient address beyond its domain, the body, or keys.
     */
    void send(String to, String subject, String text, String html) throws Exception;
}
