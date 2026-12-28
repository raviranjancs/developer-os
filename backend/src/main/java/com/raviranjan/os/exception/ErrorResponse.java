package com.raviranjan.os.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;
import org.slf4j.MDC;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponse {
    private final boolean success = false;
    private final int status;
    private final String error;
    private final String message;
    private final String path;
    private final Instant timestamp;
    /** Stable machine-readable error code (e.g. TEMPLATE_ENTITLEMENT_REQUIRED); null when none. */
    private String code;
    private Map<String, String> validationErrors;
    /** Correlation id of the request (X-Request-Id), for log tracing. */
    private final String requestId = MDC.get("requestId");

    public ErrorResponse(int status, String error, String message, String path) {
        this.status = status;
        this.error = error;
        this.message = message;
        this.path = path;
        this.timestamp = Instant.now();
    }

    public ErrorResponse(int status, String error, String message, String path, Map<String, String> validationErrors) {
        this.status = status;
        this.error = error;
        this.message = message;
        this.path = path;
        this.validationErrors = validationErrors;
        this.timestamp = Instant.now();
    }

    public ErrorResponse(int status, String error, String message, String path, String code) {
        this.status = status;
        this.error = error;
        this.message = message;
        this.path = path;
        this.code = code;
        this.timestamp = Instant.now();
    }

    public boolean isSuccess() { return success; }
    public String getCode() { return code; }
    public int getStatus() { return status; }
    public String getError() { return error; }
    public String getMessage() { return message; }
    public String getPath() { return path; }
    public Instant getTimestamp() { return timestamp; }
    public Map<String, String> getValidationErrors() { return validationErrors; }
    public String getRequestId() { return requestId; }
}
