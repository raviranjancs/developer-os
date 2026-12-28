package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.SocialPost;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface SocialPostRepository extends JpaRepository<SocialPost,UUID>{
 java.util.Optional<SocialPost> findByIdAndDeletedAtIsNull(UUID id);
 java.util.Optional<SocialPost> findByIdAndAuthorIdAndDeletedAtIsNull(UUID id, UUID authorId);
 java.util.List<SocialPost> findByAuthorIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(UUID authorId);
 java.util.List<SocialPost> findByAuthorIdAndVisibilityAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
     UUID authorId, com.raviranjan.os.domain.enums.SocialEnums.SocialVisibility visibility);

 // ---- Phase B feed candidate windows (service filters visibility/private) ----
 java.util.List<SocialPost> findByDeletedAtIsNullAndVisibilityOrderByCreatedAtDescIdDesc(
     com.raviranjan.os.domain.enums.SocialEnums.SocialVisibility visibility,
     org.springframework.data.domain.Pageable pageable);
 java.util.List<SocialPost> findByAuthorIdInAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(
     java.util.Collection<UUID> authorIds,
     org.springframework.data.domain.Pageable pageable);


 /**
  * VEYRA Phase 5 post search. PUBLIC posts for everyone; FOLLOWERS
  * posts only for the author and their followers (viewerId null =
  * anonymous). Authors must be ACTIVE with no PRIVATE profile.
  */
 @org.springframework.data.jpa.repository.Query(value = """
         select p from SocialPost p
         where p.deletedAt is null
              and exists (select u.id from User u
                          where u.id = p.authorId and u.status = :active
                            and u.deletedAt is null)
              and not exists (select pf.id from Profile pf
                              where pf.ownerId = p.authorId
                                and pf.profileVisibility = :privateVisibility)
              and (:viewerId is null
                   or (not exists (select b.id from SocialBlock b
                                   where (b.id.blockerId = :viewerId and b.id.blockedId = p.authorId)
                                      or (b.id.blockerId = p.authorId and b.id.blockedId = :viewerId))
                       and not exists (select m.id from SocialMute m
                                       where m.id.muterId = :viewerId
                                         and m.id.mutedId = p.authorId)))
              and (p.visibility = :publicVisibility
                   or (:viewerId is not null
                       and (p.authorId = :viewerId
                            or exists (select f.id from SocialFollow f
                                       where f.id.followerId = :viewerId
                                         and f.id.followeeId = p.authorId))))
              and (lower(coalesce(p.body, '')) like :pattern escape '!'
                   or lower(coalesce(p.codeBody, '')) like :pattern escape '!'
                   or exists (select u2.id from User u2
                              where u2.id = p.authorId
                                and (lower(u2.username) like :pattern escape '!'
                                     or lower(coalesce(u2.displayName, '')) like :pattern escape '!')))
         order by case when lower(coalesce(p.body, '')) like :prefix escape '!' then 1
                       else 2 end,
                  p.createdAt desc, p.id desc
         """,
         countQuery = """
         select count(p) from SocialPost p
         where p.deletedAt is null
              and exists (select u.id from User u
                          where u.id = p.authorId and u.status = :active
                            and u.deletedAt is null)
              and not exists (select pf.id from Profile pf
                              where pf.ownerId = p.authorId
                                and pf.profileVisibility = :privateVisibility)
              and (:viewerId is null
                   or (not exists (select b.id from SocialBlock b
                                   where (b.id.blockerId = :viewerId and b.id.blockedId = p.authorId)
                                      or (b.id.blockerId = p.authorId and b.id.blockedId = :viewerId))
                       and not exists (select m.id from SocialMute m
                                       where m.id.muterId = :viewerId
                                         and m.id.mutedId = p.authorId)))
              and (p.visibility = :publicVisibility
                   or (:viewerId is not null
                       and (p.authorId = :viewerId
                            or exists (select f.id from SocialFollow f
                                       where f.id.followerId = :viewerId
                                         and f.id.followeeId = p.authorId))))
              and (lower(coalesce(p.body, '')) like :pattern escape '!'
                   or lower(coalesce(p.codeBody, '')) like :pattern escape '!'
                   or exists (select u2.id from User u2
                              where u2.id = p.authorId
                                and (lower(u2.username) like :pattern escape '!'
                                     or lower(coalesce(u2.displayName, '')) like :pattern escape '!')))
         """)
 org.springframework.data.domain.Page<SocialPost> searchVisiblePosts(
         @org.springframework.data.repository.query.Param("pattern") String pattern,
         @org.springframework.data.repository.query.Param("prefix") String prefix,
         @org.springframework.data.repository.query.Param("viewerId") UUID viewerId,
         @org.springframework.data.repository.query.Param("active")
                 com.raviranjan.os.domain.enums.UserStatus active,
         @org.springframework.data.repository.query.Param("privateVisibility")
                 com.raviranjan.os.domain.enums.ProfileVisibility privateVisibility,
         @org.springframework.data.repository.query.Param("publicVisibility")
                 com.raviranjan.os.domain.enums.SocialEnums.SocialVisibility publicVisibility,
         org.springframework.data.domain.Pageable pageable);
}
