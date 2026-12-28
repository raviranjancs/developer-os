package com.raviranjan.os.service;

import com.raviranjan.os.domain.entity.NotificationPreference;
import com.raviranjan.os.domain.enums.NotificationCategory;
import com.raviranjan.os.dto.notification.NotificationPreferenceDtos.PreferenceDto;
import com.raviranjan.os.dto.notification.NotificationPreferenceDtos.PreferencesDto;
import com.raviranjan.os.dto.notification.NotificationPreferenceDtos.UpdatePreferencesRequest;
import com.raviranjan.os.exception.BadRequestException;
import com.raviranjan.os.repository.NotificationPreferenceRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * VEYRA Phase 5 notification preferences: per user, per category,
 * in-app and email channels independently.
 *
 * <p>Defaults (absent row) preserve pre-Phase-5 behaviour: in-app ON,
 * email OFF. {@code OwnerNotificationService.notifyOwner} consults
 * {@link #preferenceFor} before writing an in-app row and before
 * queueing email in the outbox, so opting out actually stops both.
 */
@Service
public class NotificationPreferenceService {

    /** Effective channel switches for one category. */
    public record Effective(boolean inAppEnabled, boolean emailEnabled) {
        public static final Effective DEFAULT = new Effective(true, false);
    }

    private final NotificationPreferenceRepository preferenceRepository;
    /** For the honest emailDeliveryConfigured flag; null in unit tests. */
    private EmailOutboxService emailOutboxService;

    public NotificationPreferenceService(
            NotificationPreferenceRepository preferenceRepository) {
        this.preferenceRepository = preferenceRepository;
    }

    @Autowired(required = false)
    public void setEmailOutboxService(EmailOutboxService emailOutboxService) {
        this.emailOutboxService = emailOutboxService;
    }

    @Transactional(readOnly = true)
    public Effective preferenceFor(UUID userId, NotificationCategory category) {
        if (userId == null || category == null) return Effective.DEFAULT;
        return preferenceRepository
                .findById(new NotificationPreference.Id(userId, category))
                .map(p -> new Effective(p.isInAppEnabled(), p.isEmailEnabled()))
                .orElse(Effective.DEFAULT);
    }

    /** Convenience: category derived from the notification type. */
    @Transactional(readOnly = true)
    public Effective preferenceForType(UUID userId, String notificationType) {
        return preferenceFor(userId, NotificationCategory.fromType(notificationType));
    }

    @Transactional(readOnly = true)
    public PreferencesDto preferences(UUID userId) {
        Map<NotificationCategory, Effective> effective =
                new EnumMap<>(NotificationCategory.class);
        for (NotificationCategory category : NotificationCategory.values()) {
            effective.put(category, Effective.DEFAULT);
        }
        if (userId != null) {
            for (NotificationPreference row
                    : preferenceRepository.findById_UserId(userId)) {
                effective.put(row.getId().getCategory(),
                        new Effective(row.isInAppEnabled(), row.isEmailEnabled()));
            }
        }
        List<PreferenceDto> list = java.util.Arrays.stream(NotificationCategory.values())
                .map(c -> new PreferenceDto(c.name(),
                        effective.get(c).inAppEnabled(),
                        effective.get(c).emailEnabled()))
                .toList();
        return new PreferencesDto(
                emailOutboxService != null && emailOutboxService.isDeliveryConfigured(),
                list);
    }

    /**
     * Apply a subset update. Every entry is validated before any row
     * is written; a null flag leaves that channel unchanged.
     */
    @Transactional
    public PreferencesDto update(UUID userId, UpdatePreferencesRequest request) {
        if (request == null || request.preferences() == null
                || request.preferences().isEmpty()) {
            throw new BadRequestException("preferences is required.");
        }
        Map<NotificationCategory, PreferenceDto> wanted =
                new EnumMap<>(NotificationCategory.class);
        for (PreferenceDto dto : request.preferences()) {
            NotificationCategory category = dto == null
                    ? null : NotificationCategory.parse(dto.category());
            if (category == null) {
                throw new BadRequestException("Unknown notification category: "
                        + (dto == null ? null : dto.category())
                        + ". Valid: CONTACT, ORGANIZATION, PUBLISH, ACCOUNT, "
                        + "SOCIAL, BILLING, SYSTEM.");
            }
            if (dto.inAppEnabled() == null && dto.emailEnabled() == null) {
                throw new BadRequestException(
                        "Provide inAppEnabled and/or emailEnabled for " + category + ".");
            }
            wanted.put(category, dto);
        }
        wanted.forEach((category, dto) -> {
            NotificationPreference.Id id =
                    new NotificationPreference.Id(userId, category);
            NotificationPreference row = preferenceRepository.findById(id)
                    .orElseGet(() -> new NotificationPreference(id));
            if (dto.inAppEnabled() != null) row.setInAppEnabled(dto.inAppEnabled());
            if (dto.emailEnabled() != null) row.setEmailEnabled(dto.emailEnabled());
            row.setUpdatedAt(Instant.now());
            preferenceRepository.save(row);
        });
        return preferences(userId);
    }
}
