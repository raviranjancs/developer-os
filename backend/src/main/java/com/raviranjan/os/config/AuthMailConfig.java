package com.raviranjan.os.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.raviranjan.os.service.AuthMailService;
import com.raviranjan.os.service.impl.LogAuthMailService;
import com.raviranjan.os.service.impl.ResendAuthMailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Selects exactly one AuthMailService bean:
 * Resend when BOTH RESEND_API_KEY (app.mail.resend.api-key) and
 * SHILP_MAIL_FROM (app.mail.resend.from) are set, otherwise the dev-only
 * log implementation. Neither implementation is a component, so there can
 * never be two beans (or zero) regardless of configuration.
 */
@Configuration
public class AuthMailConfig {

    private static final Logger log = LoggerFactory.getLogger(AuthMailConfig.class);

    @Bean
    public AuthMailService authMailService(
            @Value("${app.mail.resend.api-key:}") String resendApiKey,
            @Value("${app.mail.resend.from:}") String mailFrom,
            @Value("${app.web.base-url:http://localhost:3000}") String webBaseUrl,
            @Value("${app.auth.mail.log-tokens:false}") boolean logTokens,
            ObjectMapper objectMapper) {
        AuthMailService service = select(resendApiKey, mailFrom, webBaseUrl, logTokens, objectMapper);
        if (service instanceof ResendAuthMailService) {
            log.info("[auth-mail] Resend provider active (verification/reset emails will be sent)");
        } else {
            log.warn("[auth-mail] RESEND_API_KEY / SHILP_MAIL_FROM not both configured: "
                    + "using dev log-only mail, NO email will be sent");
        }
        return service;
    }

    /** Selection logic, extracted for tests. Never logs secret values. */
    static AuthMailService select(String resendApiKey, String mailFrom, String webBaseUrl,
                                  boolean logTokens, ObjectMapper objectMapper) {
        if (resendApiKey != null && !resendApiKey.isBlank()
                && mailFrom != null && !mailFrom.isBlank()) {
            return new ResendAuthMailService(resendApiKey.trim(), mailFrom.trim(),
                    webBaseUrl, objectMapper);
        }
        return new LogAuthMailService(logTokens);
    }
}
