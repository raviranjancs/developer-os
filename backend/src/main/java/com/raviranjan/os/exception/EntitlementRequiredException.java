package com.raviranjan.os.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * The user tried to select/publish a premium template they are not
 * entitled to (Phase 5 gate; entitlements arrive with billing in Phase 6).
 * Rendered as 403 with a stable machine-readable {@code code} so the
 * frontend can show the upgrade/paywall state without parsing messages.
 */
@ResponseStatus(HttpStatus.FORBIDDEN)
public class EntitlementRequiredException extends RuntimeException {

    public static final String CODE = "TEMPLATE_ENTITLEMENT_REQUIRED";

    public EntitlementRequiredException(String templateKey) {
        super("Template '" + templateKey + "' requires a purchase or subscription "
                + "that this account does not have.");
    }

    public String getCode() {
        return CODE;
    }
}
