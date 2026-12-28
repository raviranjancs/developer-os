package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.User;
import com.raviranjan.os.domain.enums.ProfileVisibility;
import com.raviranjan.os.domain.enums.UserStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByUsernameIgnoreCase(String username);
    Optional<User> findByEmailIgnoreCase(String email);
    boolean existsByUsernameIgnoreCase(String username);
    boolean existsByEmailIgnoreCase(String email);
    long countByStatus(UserStatus status);

    /** Phase 4: row lock serializing portfolio create/duplicate per user. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    /**
     * VEYRA Phase 5 public people search. Portable JPQL LIKE (Postgres
     * trigram indexes in V24 accelerate it; H2 runs it unchanged).
     * Only ACTIVE, non-deleted users with a PUBLIC profile and no
     * PRIVATE profile are discoverable. Patterns are pre-escaped
     * ({@code !} escape char) and lower-cased by SearchService.
     */
    @Query(value = """
            select u from User u
            where u.status = :active and u.deletedAt is null
              and (:viewerId is null or (u.id <> :viewerId
                   and not exists (select b.id from SocialBlock b
                                   where (b.id.blockerId = :viewerId and b.id.blockedId = u.id)
                                      or (b.id.blockerId = u.id and b.id.blockedId = :viewerId))))
              and exists (select p.id from Profile p
                          where p.ownerId = u.id and p.profileVisibility = :publicVisibility)
              and not exists (select p2.id from Profile p2
                              where p2.ownerId = u.id and p2.profileVisibility = :privateVisibility)
              and (lower(u.username) like :pattern escape '!'
                   or lower(coalesce(u.displayName, '')) like :pattern escape '!'
                   or exists (select p3.id from Profile p3
                              where p3.ownerId = u.id
                                and p3.profileVisibility = :publicVisibility
                                and (lower(p3.fullName) like :pattern escape '!'
                                     or lower(p3.headline) like :pattern escape '!'
                                     or lower(p3.bio) like :pattern escape '!'
                                     or lower(coalesce(p3.location, '')) like :pattern escape '!')))
            order by case when lower(u.username) = :exact then 0
                          when lower(u.username) like :prefix escape '!' then 1
                          else 2 end,
                     u.createdAt desc, u.id desc
            """,
            countQuery = """
            select count(u) from User u
            where u.status = :active and u.deletedAt is null
              and (:viewerId is null or (u.id <> :viewerId
                   and not exists (select b.id from SocialBlock b
                                   where (b.id.blockerId = :viewerId and b.id.blockedId = u.id)
                                      or (b.id.blockerId = u.id and b.id.blockedId = :viewerId))))
              and exists (select p.id from Profile p
                          where p.ownerId = u.id and p.profileVisibility = :publicVisibility)
              and not exists (select p2.id from Profile p2
                              where p2.ownerId = u.id and p2.profileVisibility = :privateVisibility)
              and (lower(u.username) like :pattern escape '!'
                   or lower(coalesce(u.displayName, '')) like :pattern escape '!'
                   or exists (select p3.id from Profile p3
                              where p3.ownerId = u.id
                                and p3.profileVisibility = :publicVisibility
                                and (lower(p3.fullName) like :pattern escape '!'
                                     or lower(p3.headline) like :pattern escape '!'
                                     or lower(p3.bio) like :pattern escape '!'
                                     or lower(coalesce(p3.location, '')) like :pattern escape '!')))
            """)
    Page<User> searchPublicPeople(@Param("viewerId") UUID viewerId,
                                  @Param("pattern") String pattern,
                                  @Param("prefix") String prefix,
                                  @Param("exact") String exact,
                                  @Param("active") UserStatus active,
                                  @Param("publicVisibility") ProfileVisibility publicVisibility,
                                  @Param("privateVisibility") ProfileVisibility privateVisibility,
                                  Pageable pageable);
}
