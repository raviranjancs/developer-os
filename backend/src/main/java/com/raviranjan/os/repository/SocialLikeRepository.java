package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.SocialLike;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface SocialLikeRepository extends JpaRepository<SocialLike,SocialLike.Id>{
 boolean existsById_UserIdAndId_PostId(UUID userId, UUID postId);
 java.util.List<SocialLike> findById_UserIdAndId_PostIdIn(UUID userId, java.util.Collection<UUID> postIds);
 java.util.List<SocialLike> findById_UserId(UUID userId);
 void deleteById_UserId(UUID userId);
}
