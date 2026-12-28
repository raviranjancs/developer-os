package com.raviranjan.os.exception;

import org.springframework.http.HttpStatus;

/**
 * Organization failure with a stable machine-readable code (VEYRA
 * Phase 2), e.g. ORG_FORBIDDEN (403), ORG_SLUG_TAKEN (409),
 * INVITE_EXPIRED (409). Rendered by GlobalExceptionHandler, same shape
 * as BillingException/AiException. Tenant isolation failures are NOT
 * this type: a non-member sees a plain 404 ResourceNotFoundException.
 */
public class OrganizationException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public OrganizationException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }

    public static OrganizationException forbidden(String message) {
        return new OrganizationException(HttpStatus.FORBIDDEN, "ORG_FORBIDDEN", message);
    }

    public static OrganizationException conflict(String code, String message) {
        return new OrganizationException(HttpStatus.CONFLICT, code, message);
    }
}
