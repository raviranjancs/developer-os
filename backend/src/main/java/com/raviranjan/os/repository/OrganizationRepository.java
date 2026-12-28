package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Organization;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationRepository extends JpaRepository<Organization, UUID> {
    /** Slugs are stored lower-case; callers pass a normalized slug. */
    Optional<Organization> findBySlug(String slug);
    boolean existsBySlug(String slug);
    boolean existsBySlugAndIdNot(String slug, UUID id);
    List<Organization> findByIdIn(Collection<UUID> ids);
}
