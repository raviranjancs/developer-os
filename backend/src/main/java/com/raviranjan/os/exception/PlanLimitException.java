package com.raviranjan.os.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Social Phase E plan limit / premium-only feature. 403 + stable code
 * so the web UI can show the upgrade path (PREMIUM_REQUIRED) or the
 * reached cap (ORG_MEMBER_LIMIT_REACHED, BUSINESS_PRODUCT_LIMIT_REACHED).
 */
@ResponseStatus(HttpStatus.FORBIDDEN)
public class PlanLimitException extends RuntimeException {
    public static final String PREMIUM_CODE = "PREMIUM_REQUIRED";
    private final String code;
    public PlanLimitException(String code, String message) {
        super(message);
        this.code = code;
    }
    public String getCode() { return code; }
}
