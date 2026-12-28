package com.raviranjan.os.domain.enums;

import java.util.Locale;

/**
 * VEYRA Phase 5 notification-preference categories. A notification's
 * free-form {@code type} (CONTACT, ORGANIZATION_INVITE, PUBLISH, ...)
 * maps to exactly one category; preferences are stored per category.
 * Unknown types fall back to {@link #SYSTEM} so a new producer type is
 * never silently uncontrollable.
 */
public enum NotificationCategory {
    CONTACT,
    ORGANIZATION,
    PUBLISH,
    ACCOUNT,
    SOCIAL,
    BILLING,
    SYSTEM;

    public static NotificationCategory fromType(String type) {
        if (type == null || type.isBlank()) return SYSTEM;
        String t = type.trim().toUpperCase(Locale.ROOT);
        if (t.contains("CONTACT") || t.contains("INQUIRY") || t.contains("ENQUIRY")) return CONTACT;
        if (t.startsWith("ORGANIZATION") || t.startsWith("ORG_") || t.contains("INVITE")) return ORGANIZATION;
        if (t.contains("PUBLISH")) return PUBLISH;
        if (t.contains("ACCOUNT") || t.contains("USERNAME") || t.contains("SECURITY")) return ACCOUNT;
        if (t.startsWith("SOCIAL") || t.contains("FOLLOW") || t.contains("LIKE")
                || t.contains("COMMENT") || t.contains("MENTION")) return SOCIAL;
        if (t.contains("BILLING") || t.contains("SUBSCRIPTION") || t.contains("PAYMENT")
                || t.contains("ENTITLEMENT")) return BILLING;
        return SYSTEM;
    }

    /** Parse a client-supplied category; null when unknown (caller 400s). */
    public static NotificationCategory parse(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
