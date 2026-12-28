package com.raviranjan.os.dto.notification;

import java.util.List;

/** VEYRA Phase 5 notification-preference payloads. */
public final class NotificationPreferenceDtos {
    private NotificationPreferenceDtos() {}

    /** One category. On update, a null flag means "leave unchanged". */
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    public record PreferenceDto(String category, Boolean inAppEnabled,
                                Boolean emailEnabled) {}

    /**
     * Full preference view: every category (defaults merged in).
     * {@code emailDeliveryConfigured} is honest server state — when
     * false, email-enabled notifications are queued in email_outbox
     * but nothing is delivered until a mail provider is configured.
     */
    public record PreferencesDto(boolean emailDeliveryConfigured,
                                 List<PreferenceDto> preferences) {}

    /**
     * PUT body: any subset of categories. Unknown fields (e.g. the
     * round-tripped emailDeliveryConfigured server-state flag) are
     * ignored rather than rejected.
     */
    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown = true)
    public record UpdatePreferencesRequest(List<PreferenceDto> preferences) {}
}
