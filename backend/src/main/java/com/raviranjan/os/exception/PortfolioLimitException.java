package com.raviranjan.os.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Portfolio count limit for the account's plan (Phase 11). 403 + stable code. */
@ResponseStatus(HttpStatus.FORBIDDEN)
public class PortfolioLimitException extends RuntimeException {
    public static final String PREMIUM_CODE = "PREMIUM_REQUIRED";
    public static final String LIMIT_CODE = "PORTFOLIO_LIMIT_REACHED";
    private final String code;
    public PortfolioLimitException(String code, String message) {
        super(message);
        this.code = code;
    }
    public String getCode() { return code; }
}
