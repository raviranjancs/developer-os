package com.raviranjan.os.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.config.AuthMailConfig;
import com.raviranjan.os.service.AuthMailService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Flow;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Phase 3 auth mail: bean selection (Resend only when key + from are both
 * configured), payload/link building, and send behaviour against a
 * stubbed HttpClient — no network is touched.
 */
class AuthMailServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void resendSelectedOnlyWhenKeyAndFromBothPresent() {
        AuthMailConfig config = new AuthMailConfig();
        assertInstanceOf(ResendAuthMailService.class,
                config.authMailService("test-key", "Shilp <no-reply@example.com>",
                        "https://app.example.com", false, objectMapper));
        assertInstanceOf(LogAuthMailService.class,
                config.authMailService("", "Shilp <no-reply@example.com>",
                        "https://app.example.com", false, objectMapper));
        assertInstanceOf(LogAuthMailService.class,
                config.authMailService("test-key", "  ",
                        "https://app.example.com", false, objectMapper));
        assertInstanceOf(LogAuthMailService.class,
                config.authMailService(null, null, null, false, objectMapper));
    }

    @Test
    void payloadAndLinksAreBuiltWithoutNetwork() throws Exception {
        String link = ResendAuthMailService.buildLink(
                "https://app.example.com/", "/verify-email", "tok en+/=");
        assertEquals("https://app.example.com/verify-email?token=tok+en%2B%2F%3D", link);
        assertEquals("http://localhost:3000/reset-password?token=abc",
                ResendAuthMailService.buildLink("", "/reset-password", "abc"));

        String payload = ResendAuthMailService.buildPayload(objectMapper,
                "Shilp <no-reply@example.com>", "alice@example.com",
                "Verify your Shilp email", "text " + link, "<a href=\"" + link + "\">Verify</a>");
        JsonNode json = objectMapper.readTree(payload);
        assertEquals("Shilp <no-reply@example.com>", json.get("from").asText());
        assertEquals("alice@example.com", json.get("to").get(0).asText());
        assertEquals("Verify your Shilp email", json.get("subject").asText());
        assertTrue(json.get("text").asText().contains(link));
        assertTrue(json.get("html").asText().contains(link));
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendPostsToResendWithBearerKeyAndLink() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(response);

        AuthMailService mail = new ResendAuthMailService("test-key",
                "Shilp <no-reply@example.com>", "https://app.example.com",
                objectMapper, httpClient);
        mail.sendPasswordReset("alice@example.com", "raw-token-123");

        ArgumentCaptor<HttpRequest> captor = ArgumentCaptor.forClass(HttpRequest.class);
        verify(httpClient).send(captor.capture(), any(HttpResponse.BodyHandler.class));
        HttpRequest request = captor.getValue();
        assertEquals("https://api.resend.com/emails", request.uri().toString());
        assertEquals("POST", request.method());
        assertEquals("Bearer test-key",
                request.headers().firstValue("Authorization").orElseThrow());
        assertEquals("application/json",
                request.headers().firstValue("Content-Type").orElseThrow());
        String body = readBody(request);
        assertTrue(body.contains("https://app.example.com/reset-password?token=raw-token-123"));
        assertTrue(body.contains("Reset your Shilp password"));
        assertFalse(body.contains("test-key"), "API key must only be in the header");
    }

    @Test
    @SuppressWarnings("unchecked")
    void sendFailuresAreSwallowedSoAuthFlowNeverBreaks() throws Exception {
        HttpClient httpClient = mock(HttpClient.class);
        HttpResponse<String> rejected = mock(HttpResponse.class);
        when(rejected.statusCode()).thenReturn(422);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenReturn(rejected)
                .thenThrow(new IOException("connection refused"));

        AuthMailService mail = new ResendAuthMailService("test-key",
                "Shilp <no-reply@example.com>", "https://app.example.com",
                objectMapper, httpClient);
        assertDoesNotThrow(() -> mail.sendEmailVerification("alice@example.com", "tok"));
        assertDoesNotThrow(() -> mail.sendEmailVerification("alice@example.com", "tok"));
    }

    private String readBody(HttpRequest request) {
        StringBuilder body = new StringBuilder();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<>() {
            @Override public void onSubscribe(Flow.Subscription subscription) {
                subscription.request(Long.MAX_VALUE);
            }
            @Override public void onNext(ByteBuffer item) {
                body.append(StandardCharsets.UTF_8.decode(item));
            }
            @Override public void onError(Throwable throwable) { fail(throwable); }
            @Override public void onComplete() { }
        });
        return body.toString();
    }
}
