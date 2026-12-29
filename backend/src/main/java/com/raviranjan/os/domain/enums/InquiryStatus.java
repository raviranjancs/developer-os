package com.raviranjan.os.domain.enums;

public enum InquiryStatus {
    NEW,
    CONTACTED,
    INTERVIEW,
    NEGOTIATION,
    COMPLETED,
    /** Phase 10 business pipeline terminal state (New -> Contacted -> Closed). */
    CLOSED,
    REJECTED
}
