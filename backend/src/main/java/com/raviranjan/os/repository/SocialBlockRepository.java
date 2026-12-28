package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.SocialBlock;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface SocialBlockRepository extends JpaRepository<SocialBlock,SocialBlock.Id>{
 boolean existsById_BlockerIdAndId_BlockedId(UUID blockerId, UUID blockedId);
 List<SocialBlock> findById_BlockerIdOrderByCreatedAtDesc(UUID blockerId);
 List<SocialBlock> findById_BlockedId(UUID blockedId);
 void deleteById_BlockerId(UUID blockerId);
 void deleteById_BlockedId(UUID blockedId);
}
