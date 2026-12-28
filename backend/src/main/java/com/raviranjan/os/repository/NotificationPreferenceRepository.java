package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.NotificationPreference;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface NotificationPreferenceRepository
        extends JpaRepository<NotificationPreference, NotificationPreference.Id> {
    List<NotificationPreference> findById_UserId(UUID userId);
}
