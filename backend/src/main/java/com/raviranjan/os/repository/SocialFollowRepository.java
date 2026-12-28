package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.SocialFollow;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface SocialFollowRepository extends JpaRepository<SocialFollow,SocialFollow.Id>{
 boolean existsById_FollowerIdAndId_FolloweeId(UUID followerId, UUID followeeId);
 java.util.List<SocialFollow> findById_FolloweeIdOrderByCreatedAtDesc(UUID followeeId);
 java.util.List<SocialFollow> findById_FollowerIdOrderByCreatedAtDesc(UUID followerId);
 long countById_FolloweeId(UUID followeeId);
 long countById_FollowerId(UUID followerId);
 void deleteById_FollowerId(UUID followerId);
 void deleteById_FolloweeId(UUID followeeId);
}
