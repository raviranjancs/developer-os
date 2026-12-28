package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.SocialSave;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface SocialSaveRepository extends JpaRepository<SocialSave,SocialSave.Id>{
 boolean existsById_UserIdAndId_PostId(UUID userId, UUID postId);
 java.util.List<SocialSave> findById_UserIdAndId_PostIdIn(UUID userId, java.util.Collection<UUID> postIds);
 java.util.List<SocialSave> findById_UserIdOrderByCreatedAtDesc(UUID userId);
 void deleteById_UserId(UUID userId);
}
