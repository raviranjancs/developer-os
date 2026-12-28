package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Profile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ProfileRepository extends JpaRepository<Profile, UUID> {
    /** Earliest (default-portfolio/legacy) profile; per-portfolio rows may coexist (Phase 4). */
    Optional<Profile> findFirstByOwnerIdOrderByCreatedAtAsc(UUID ownerId);
    List<Profile> findByOwnerIdOrderByCreatedAtAsc(UUID ownerId);
    default Optional<Profile> findByOwnerId(UUID ownerId) {
        return findFirstByOwnerIdOrderByCreatedAtAsc(ownerId);
    }
    List<Profile> findByOwnerIdIn(Collection<UUID> ownerIds);
    /** Legacy platform-owner profile (public site / admin CMS). */
    Optional<Profile> findFirstByOwnerIdIsNullOrderByCreatedAtAsc();
    boolean existsByOwnerIdIsNull();
}
