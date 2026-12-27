package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.SocialLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Social links have no owner_id column; they are scoped through the
 * owning Profile (Phase 3 /me API always resolves the caller's own
 * profile first, so another user's link is indistinguishable from a
 * missing one).
 */
@Repository
public interface SocialLinkRepository extends JpaRepository<SocialLink, UUID> {
    List<SocialLink> findByProfileIdOrderByDisplayOrderAscCreatedAtAsc(UUID profileId);
    Optional<SocialLink> findByIdAndProfileId(UUID id, UUID profileId);
    long countByProfileId(UUID profileId);
}
