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
}
