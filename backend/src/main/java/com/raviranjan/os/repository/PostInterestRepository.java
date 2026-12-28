package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.PostInterest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface PostInterestRepository extends JpaRepository<PostInterest,PostInterest.Id>{
 List<PostInterest> findById_PostId(UUID postId);
 List<PostInterest> findById_PostIdIn(Collection<UUID> postIds);
 void deleteById_PostId(UUID postId);
}
