package com.raviranjan.os.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.service.AuthMailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Resend-backed auth email (Phase 3). Selected by AuthMailConfig only when
 * both RESEND_API_KEY and SHILP_MAIL_FROM are configured; otherwise the
 * dev LogAuthMailService is used. Links point at the web app
 * (SHILP_WEB_BASE_URL, default http://localhost:3000).
 *
 * The API key and raw tokens are never logged. Delivery failures are
 * logged (status / error type only) and swallowed so the auth flow
 * (register, forgot-password) never breaks because email is down; the
 * log line never claims a delivery that did not happen.
 */
public class ResendAuthMailService implements AuthMailService {

    private static final Logger log = LoggerFactory.getLogger(ResendAuthMailService.class);
    static final URI RESEND_ENDPOINT = URI.create("https://api.resend.com/emails");

    private final String apiKey;
    private final String from;
    private final String webBaseUrl;
    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    public ResendAuthMailService(String apiKey, String from, String webBaseUrl, ObjectMapper objectMapper) {
        this(apiKey, from, webBaseUrl, objectMapper,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    /** Test seam: inject a stubbed HttpClient so no network is touched. */
    ResendAuthMailService(String apiKey, String from, String webBaseUrl,
                          ObjectMapper objectMapper, HttpClient httpClient) {
        this.apiKey = apiKey;
        this.from = from;
        this.webBaseUrl = webBaseUrl == null || webBaseUrl.isBlank()
                ? "http://localhost:3000" : webBaseUrl.trim();
        this.objectMapper = objectMapper;
        this.httpClient = httpClient;
    }

    @Override
    public void sendEmailVerification(String email, String rawToken) {
        String link = buildLink(webBaseUrl, "/verify-email", rawToken);
        send(email, "Verify your Shilp email",
                "Welcome to Shilp.\n\nConfirm your email address by opening this link:\n" + link
                        + "\n\nIf you did not create a Shilp account, you can ignore this email.",
                "<p>Welcome to Shilp.</p><p>Confirm your email address:</p>"
                        + "<p><a href=\"" + escapeHtml(link) + "\">Verify my email</a></p>"
                        + "<p>If you did not create a Shilp account, you can ignore this email.</p>");
    }

    @Override
    public void sendPasswordReset(String email, String rawToken) {
        String link = buildLink(webBaseUrl, "/reset-password", rawToken);
        send(email, "Reset your Shilp password",
                "We received a request to reset your Shilp password.\n\n"
                        + "Choose a new password by opening this link:\n" + link
                        + "\n\nIf you did not request this, you can ignore this email; "
                        + "your password will not change.",
                "<p>We received a request to reset your Shilp password.</p>"
                        + "<p><a href=\"" + escapeHtml(link) + "\">Reset my password</a></p>"
                        + "<p>If you did not request this, you can ignore this email; "
                        + "your password will not change.</p>");
    }

    private void send(String email, String subject, String text, String html) {
        try {
            HttpRequest request = HttpRequest.newBuilder(RESEND_ENDPOINT)
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(
                            buildPayload(objectMapper, from, email, subject, text, html)))
                    .build();
            HttpResponse<String> response =
                    httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                log.info("[auth-mail] Sent '{}' via Resend to domain {}", subject, domainOf(email));
            } else {
                // Status only: the response body is not needed and must not
                // be echoed into logs alongside account data.
                log.warn("[auth-mail] Resend rejected '{}' for domain {} with HTTP {} "
                        + "(email NOT delivered)", subject, domainOf(email), response.statusCode());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("[auth-mail] Interrupted sending '{}' to domain {} (email NOT delivered)",
                    subject, domainOf(email));
        } catch (Exception e) {
            log.warn("[auth-mail] Failed sending '{}' to domain {}: {} (email NOT delivered)",
                    subject, domainOf(email), e.getClass().getSimpleName());
        }
    }

    /** Resend JSON payload; extracted so it is testable without network. */
    public static String buildPayload(ObjectMapper objectMapper, String from, String to,
                               String subject, String text, String html)
            throws JsonProcessingException {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", from);
        payload.put("to", List.of(to));
        payload.put("subject", subject);
        payload.put("text", text);
        payload.put("html", html);
        return objectMapper.writeValueAsString(payload);
    }

    static String buildLink(String webBaseUrl, String path, String rawToken) {
        String base = webBaseUrl == null || webBaseUrl.isBlank()
                ? "http://localhost:3000" : webBaseUrl.trim();
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base + path + "?token=" + URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
    }

    private String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String domainOf(String email) {
        if (email == null) return "unknown";
        int at = email.lastIndexOf('@');
        return at >= 0 ? email.substring(at + 1) : "unknown";
    }
}
