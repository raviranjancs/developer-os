package com.raviranjan.os.service.mail;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.service.impl.ResendAuthMailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * Resend-backed transport, configured by the same env as auth mail:
 * RESEND_API_KEY (app.mail.resend.api-key) + SHILP_MAIL_FROM
 * (app.mail.resend.from). Both must be set; otherwise
 * {@link #isConfigured()} is false and the outbox stays queued —
 * no fake delivery, matching AuthMailConfig's honest dev mode.
 */
@Component
public class ResendMailTransport implements MailTransport {

    private static final Logger log = LoggerFactory.getLogger(ResendMailTransport.class);
    static final URI RESEND_ENDPOINT = URI.create("https://api.resend.com/emails");

    private final String apiKey;
    private final String from;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Autowired
    public ResendMailTransport(
            @Value("${app.mail.resend.api-key:}") String apiKey,
            @Value("${app.mail.resend.from:}") String from,
            ObjectMapper objectMapper) {
        this(apiKey, from, objectMapper,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    /** Test seam: stubbed HttpClient, no network. */
    ResendMailTransport(String apiKey, String from, ObjectMapper objectMapper,
                        HttpClient httpClient) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.from = from == null ? "" : from.trim();
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isBlank() && !from.isBlank();
    }

    @Override
    public void send(String to, String subject, String text, String html) throws Exception {
        if (!isConfigured()) {
            throw new IllegalStateException("Mail transport is not configured");
        }
        HttpRequest request = HttpRequest.newBuilder(RESEND_ENDPOINT)
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(
                        ResendAuthMailService.buildPayload(
                                objectMapper, from, to, subject, text, html)))
                .build();
        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            // Status only; the response body is not echoed anywhere.
            throw new IllegalStateException(
                    "Resend rejected the message with HTTP " + response.statusCode());
        }
        log.info("[mail-outbox] Sent '{}' via Resend to domain {}",
                subject, domainOf(to));
    }

    private static String domainOf(String email) {
        if (email == null) return "unknown";
        int at = email.lastIndexOf('@');
        return at >= 0 ? email.substring(at + 1) : "unknown";
    }
}
