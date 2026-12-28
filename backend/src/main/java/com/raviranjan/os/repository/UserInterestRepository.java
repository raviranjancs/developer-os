package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.UserInterest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface UserInterestRepository extends JpaRepository<UserInterest,UserInterest.Id>{
 List<UserInterest> findById_UserId(UUID userId);
 List<UserInterest> findById_UserIdIn(Collection<UUID> userIds);
 void deleteById_UserId(UUID userId);
}
