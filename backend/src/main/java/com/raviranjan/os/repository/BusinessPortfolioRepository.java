package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.BusinessPortfolio;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface BusinessPortfolioRepository extends JpaRepository<BusinessPortfolio,UUID> {
 Optional<BusinessPortfolio> findByOwnerId(UUID ownerId);
 Optional<BusinessPortfolio> findBySlugIgnoreCase(String slug);
 boolean existsBySlugIgnoreCaseAndOwnerIdNot(String slug,UUID ownerId);
 List<BusinessPortfolio> findByPublishedAtIsNotNull();
 Optional<BusinessPortfolio> findByOrganizationId(UUID organizationId);
 List<BusinessPortfolio> findByOrganizationIdIn(Collection<UUID> organizationIds);

 /**
  * Public business search: published businesses only — the same gate
  * as the public /b/{slug} page (publishedAt + snapshot present), so
  * drafts/unpublished businesses are undiscoverable. Matches the
  * public-facing text fields only; contact fields (email/phone/
  * whatsapp) are deliberately not searchable. Portable JPQL LIKE;
  * patterns pre-escaped by SearchService.
  */
 @org.springframework.data.jpa.repository.Query(value = """
         select b from BusinessPortfolio b
         where b.publishedAt is not null
           and b.publishedSnapshot is not null
           and (lower(b.slug) like :pattern escape '!'
                or lower(b.name) like :pattern escape '!'
                or lower(coalesce(b.tagline, '')) like :pattern escape '!'
                or lower(coalesce(b.about, '')) like :pattern escape '!'
                or lower(coalesce(b.address, '')) like :pattern escape '!')
         order by case when lower(b.slug) = :exact or lower(b.name) = :exact then 0
                       when lower(b.slug) like :prefix escape '!'
                            or lower(b.name) like :prefix escape '!' then 1
                       else 2 end,
                  b.publishedAt desc, b.id desc
         """,
         countQuery = """
         select count(b) from BusinessPortfolio b
         where b.publishedAt is not null
           and b.publishedSnapshot is not null
           and (lower(b.slug) like :pattern escape '!'
                or lower(b.name) like :pattern escape '!'
                or lower(coalesce(b.tagline, '')) like :pattern escape '!'
                or lower(coalesce(b.about, '')) like :pattern escape '!'
                or lower(coalesce(b.address, '')) like :pattern escape '!')
         """)
 org.springframework.data.domain.Page<BusinessPortfolio> searchPublicBusinesses(
         @org.springframework.data.repository.query.Param("pattern") String pattern,
         @org.springframework.data.repository.query.Param("prefix") String prefix,
         @org.springframework.data.repository.query.Param("exact") String exact,
         org.springframework.data.domain.Pageable pageable);
}
