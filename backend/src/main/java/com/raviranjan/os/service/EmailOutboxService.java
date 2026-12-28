package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.EmailOutbox;
import com.raviranjan.os.repository.EmailOutboxRepository;
import com.raviranjan.os.service.mail.MailTransport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * VEYRA Phase 5 email outbox queue + dispatcher.
 *
 * <p>Honest disabled state: when no mail provider is configured
 * (RESEND_API_KEY / SHILP_MAIL_FROM unset), {@link #isDeliveryConfigured()}
 * is false, the scheduled dispatcher is a no-op, and enqueued rows
 * stay PENDING — nothing is marked sent, dropped, or faked. Once a
 * provider is configured the backlog drains oldest-first with
 * exponential backoff up to {@code app.mail.outbox.max-attempts}.
 *
 * <p>Enqueue is idempotent on {@code dedupeKey} (when given): a
 * producer retrying in the same flow cannot double-send.
 */
@Service
public class EmailOutboxService {

    private static final Logger log = LoggerFactory.getLogger(EmailOutboxService.class);
    static final int MAX_SUBJECT = 300;
    static final int MAX_BODY = 50_000;

    private final EmailOutboxRepository outboxRepository;
    private final MailTransport transport;

    @Value("${app.mail.outbox.batch-size:20}")
    private int batchSize = 20;

    @Value("${app.mail.outbox.max-attempts:5}")
    private int maxAttempts = 5;

    public EmailOutboxService(EmailOutboxRepository outboxRepository,
                              MailTransport transport) {
        this.outboxRepository = outboxRepository;
        this.transport = transport;
    }

    public boolean isDeliveryConfigured() {
        return transport != null && transport.isConfigured();
    }

    /**
     * Queue one email. Returns the row (existing row when the
     * dedupeKey was already enqueued), or null when the recipient is
     * blank/invalid — callers treat that as "no email", never an error
     * that breaks the domain flow.
     */
    @Transactional
    public EmailOutbox enqueue(UUID userId, String recipientEmail, String subject,
                               String bodyText, String bodyHtml,
                               String category, String dedupeKey) {
        if (recipientEmail == null || recipientEmail.isBlank()
                || !recipientEmail.contains("@")) {
            return null;
        }
        if (dedupeKey != null && !dedupeKey.isBlank()) {
            var existing = outboxRepository.findByDedupeKey(dedupeKey.trim());
            if (existing.isPresent()) return existing.get();
        }
        EmailOutbox row = new EmailOutbox();
        row.setUserId(userId);
        row.setRecipientEmail(recipientEmail.trim());
        row.setSubject(truncate(subject != null && !subject.isBlank()
                ? subject.trim() : "(no subject)", MAX_SUBJECT));
        row.setBodyText(truncate(bodyText != null ? bodyText : "", MAX_BODY));
        row.setBodyHtml(bodyHtml == null ? null : truncate(bodyHtml, MAX_BODY));
        row.setCategory(category);
        row.setDedupeKey(dedupeKey == null || dedupeKey.isBlank()
                ? null : dedupeKey.trim());
        row.setStatus(EmailOutbox.Status.PENDING);
        row.setAttempts(0);
        row.setNextAttemptAt(Instant.now());
        return outboxRepository.save(row);
    }

    /**
     * Scheduled drain. Disabled (no-op, returns 0) unless a mail
     * provider is configured — queued mail is preserved, not sent.
     */
    @Scheduled(fixedDelayString = "${app.mail.outbox.poll-ms:60000}",
            initialDelayString = "${app.mail.outbox.initial-delay-ms:30000}")
    public void dispatchScheduled() {
        dispatchDue();
    }

    /**
     * Send due rows oldest-first. Returns how many were sent.
     * Each row is attempted at most once per call; failures record
     * lastError (type/message only, truncated) and back off
     * 1m, 2m, 4m, ... until maxAttempts, then stay FAILED.
     * Deliberately not one big transaction: each row's state commits
     * independently (repository transactions), so a crash mid-batch
     * cannot roll back already-sent rows into a duplicate resend.
     * Single-instance dispatcher; multi-instance would need row
     * claiming (SELECT ... FOR UPDATE SKIP LOCKED).
     */
    public int dispatchDue() {
        if (!isDeliveryConfigured()) {
            long queued = outboxRepository.countByStatus(EmailOutbox.Status.PENDING);
            if (queued > 0) {
                log.warn("[mail-outbox] {} email(s) queued but no mail provider "
                        + "is configured (RESEND_API_KEY/SHILP_MAIL_FROM); "
                        + "nothing sent", queued);
            }
            return 0;
        }
        List<EmailOutbox> due = outboxRepository.findDue(
                List.of(EmailOutbox.Status.PENDING, EmailOutbox.Status.FAILED),
                Instant.now(), PageRequest.of(0, Math.max(1, batchSize)));
        int sent = 0;
        for (EmailOutbox row : due) {
            if (row.getAttempts() >= Math.max(1, maxAttempts)) continue;
            row.setStatus(EmailOutbox.Status.SENDING);
            row.setAttempts(row.getAttempts() + 1);
            outboxRepository.save(row);
            try {
                transport.send(row.getRecipientEmail(), row.getSubject(),
                        row.getBodyText(), row.getBodyHtml());
                row.setStatus(EmailOutbox.Status.SENT);
                row.setSentAt(Instant.now());
                row.setLastError(null);
                row.setNextAttemptAt(null);
                sent++;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                markFailed(row, e);
                outboxRepository.save(row);
                break;
            } catch (Exception e) {
                markFailed(row, e);
            }
            outboxRepository.save(row);
        }
        return sent;
    }

    private void markFailed(EmailOutbox row, Exception e) {
        row.setStatus(EmailOutbox.Status.FAILED);
        String message = e.getMessage();
        row.setLastError(truncate(e.getClass().getSimpleName()
                + (message == null || message.isBlank() ? "" : ": " + message), 500));
        if (row.getAttempts() >= Math.max(1, maxAttempts)) {
            row.setNextAttemptAt(null);
            log.warn("[mail-outbox] Giving up on outbox row {} after {} attempts: {}",
                    row.getId(), row.getAttempts(), row.getLastError());
        } else {
            long backoffMinutes = 1L << Math.min(6, row.getAttempts() - 1);
            row.setNextAttemptAt(Instant.now().plus(Duration.ofMinutes(backoffMinutes)));
        }
    }

    private static String truncate(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }
}
