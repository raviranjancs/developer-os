package com.raviranjan.os.exception;

import org.springframework.http.HttpStatus;

/**
 * Billing failure with a stable machine-readable code (Phase 6), e.g.
 * PAYMENTS_NOT_CONFIGURED (503), ALREADY_ENTITLED (409),
 * INVALID_WEBHOOK_SIGNATURE (401). Rendered by GlobalExceptionHandler.
 */
public class BillingException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public BillingException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }

    public static BillingException paymentsNotConfigured() {
        return new BillingException(HttpStatus.SERVICE_UNAVAILABLE,
                "PAYMENTS_NOT_CONFIGURED",
                "Payments are not configured on this deployment yet.");
    }

    public static BillingException alreadyEntitled(String templateKey) {
        return new BillingException(HttpStatus.CONFLICT, "ALREADY_ENTITLED",
                "You already own template '" + templateKey + "'.");
    }

    public static BillingException invalidWebhookSignature() {
        return new BillingException(HttpStatus.UNAUTHORIZED,
                "INVALID_WEBHOOK_SIGNATURE", "Webhook signature verification failed.");
    }
}
