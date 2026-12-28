package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.SocialComment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface SocialCommentRepository extends JpaRepository<SocialComment,UUID>{
 java.util.List<SocialComment> findByPostIdAndDeletedAtIsNullOrderByCreatedAtAscIdAsc(UUID postId);
 java.util.Optional<SocialComment> findByIdAndAuthorIdAndDeletedAtIsNull(UUID id, UUID authorId);
 java.util.Optional<SocialComment> findByIdAndDeletedAtIsNull(UUID id);
 java.util.List<SocialComment> findByAuthorIdAndDeletedAtIsNull(UUID authorId);
}
