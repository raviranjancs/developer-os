package com.raviranjan.os.domain.enums;

/** How a Showcase template is priced (Phase 5). Billing itself is Phase 6. */
public enum TemplatePricingType {
    FREE,
    ONE_TIME,
    SUBSCRIPTION;

    public boolean isPremium() {
        return this != FREE;
    }
}
