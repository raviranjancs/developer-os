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

    /**
     * VEYRA Phase 5 public organization search: PUBLIC orgs only.
     * Portable JPQL LIKE; patterns pre-escaped by SearchService.
     */
    @org.springframework.data.jpa.repository.Query(value = """
            select o from Organization o
            where o.visibility = :visibility
              and (lower(o.slug) like :pattern escape '!'
                   or lower(o.name) like :pattern escape '!'
                   or lower(coalesce(o.description, '')) like :pattern escape '!'
                   or lower(coalesce(o.location, '')) like :pattern escape '!')
            order by case when lower(o.slug) = :exact or lower(o.name) = :exact then 0
                          when lower(o.slug) like :prefix escape '!'
                               or lower(o.name) like :prefix escape '!' then 1
                          else 2 end,
                     o.createdAt desc, o.id desc
            """,
            countQuery = """
            select count(o) from Organization o
            where o.visibility = :visibility
              and (lower(o.slug) like :pattern escape '!'
                   or lower(o.name) like :pattern escape '!'
                   or lower(coalesce(o.description, '')) like :pattern escape '!'
                   or lower(coalesce(o.location, '')) like :pattern escape '!')
            """)
    org.springframework.data.domain.Page<Organization> searchPublicOrganizations(
            @org.springframework.data.repository.query.Param("pattern") String pattern,
            @org.springframework.data.repository.query.Param("prefix") String prefix,
            @org.springframework.data.repository.query.Param("exact") String exact,
            @org.springframework.data.repository.query.Param("visibility")
                    com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationVisibility visibility,
            org.springframework.data.domain.Pageable pageable);
}
