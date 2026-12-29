package com.raviranjan.os.repository;


import com.raviranjan.os.domain.entity.Article;
import com.raviranjan.os.domain.enums.ArticleStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ArticleRepository extends JpaRepository<Article, UUID>, JpaSpecificationExecutor<Article> {

    Optional<Article> findBySlugAndDeletedAtIsNull(String slug);

    Optional<Article> findByIdAndDeletedAtIsNull(UUID id);

    Page<Article> findAllByDeletedAtIsNull(Pageable pageable);

    Page<Article> findByStatusAndDeletedAtIsNull(ArticleStatus status, Pageable pageable);

    boolean existsBySlugAndDeletedAtIsNull(String slug);

    // Phase 10 owner-scoped (Writing module + public snapshot).
    List<Article> findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID ownerId);

    Optional<Article> findByIdAndOwnerIdAndDeletedAtIsNull(UUID id, UUID ownerId);

    // Phase 8A public article by owner + slug (status checked by caller
    // query: only PUBLISHED is ever passed from the public service).
    Optional<Article> findByOwnerIdAndSlugIgnoreCaseAndStatusAndDeletedAtIsNull(
            UUID ownerId, String slug, ArticleStatus status);

    // Snapshot query (Phase 8A: tags ride along for the writing cards;
    // fetch them eagerly so the builder never lazy-loads per article).
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "tags")
    List<Article> findByOwnerIdAndStatusAndDeletedAtIsNullOrderByPublishedAtDescCreatedAtDesc(
            UUID ownerId, ArticleStatus status);

    // Slug is globally unique (legacy constraint), including soft-deleted rows.
    boolean existsBySlug(String slug);
    long countByOwnerIdAndDeletedAtIsNull(UUID ownerId);


    boolean existsBySlugAndIdNot(String slug, UUID id);

    /**
     * VEYRA Phase 5 public article search: PUBLISHED, non-deleted,
     * owner ACTIVE with no PRIVATE profile (legacy owner-null rows
     * included, matching the legacy public article API).
     */
    @org.springframework.data.jpa.repository.Query(value = """
            select a from Article a
            where a.status = :status and a.deletedAt is null
              and (a.ownerId is null
                   or (exists (select u.id from User u
                               where u.id = a.ownerId and u.status = :active
                                 and u.deletedAt is null)
                       and not exists (select pf.id from Profile pf
                                       where pf.ownerId = a.ownerId
                                         and pf.profileVisibility = :privateVisibility)))
              and (lower(a.title) like :pattern escape '!'
                   or lower(a.slug) like :pattern escape '!'
                   or lower(coalesce(a.summary, '')) like :pattern escape '!'
                   or lower(a.content) like :pattern escape '!')
            order by case when lower(a.title) = :exact or lower(a.slug) = :exact then 0
                          when lower(a.title) like :prefix escape '!'
                               or lower(a.slug) like :prefix escape '!' then 1
                          else 2 end,
                     a.createdAt desc, a.id desc
            """,
            countQuery = """
            select count(a) from Article a
            where a.status = :status and a.deletedAt is null
              and (a.ownerId is null
                   or (exists (select u.id from User u
                               where u.id = a.ownerId and u.status = :active
                                 and u.deletedAt is null)
                       and not exists (select pf.id from Profile pf
                                       where pf.ownerId = a.ownerId
                                         and pf.profileVisibility = :privateVisibility)))
              and (lower(a.title) like :pattern escape '!'
                   or lower(a.slug) like :pattern escape '!'
                   or lower(coalesce(a.summary, '')) like :pattern escape '!'
                   or lower(a.content) like :pattern escape '!')
            """)
    Page<Article> searchPublicArticles(
            @org.springframework.data.repository.query.Param("pattern") String pattern,
            @org.springframework.data.repository.query.Param("prefix") String prefix,
            @org.springframework.data.repository.query.Param("exact") String exact,
            @org.springframework.data.repository.query.Param("status") ArticleStatus status,
            @org.springframework.data.repository.query.Param("active")
                    com.raviranjan.os.domain.enums.UserStatus active,
            @org.springframework.data.repository.query.Param("privateVisibility")
                    com.raviranjan.os.domain.enums.ProfileVisibility privateVisibility,
            Pageable pageable);
}
