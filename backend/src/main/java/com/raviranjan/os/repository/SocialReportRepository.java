package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.SocialReport;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface SocialReportRepository extends JpaRepository<SocialReport,UUID>{
 List<SocialReport> findByReporterIdOrderByCreatedAtDesc(UUID reporterId);
 List<SocialReport> findByStatusOrderByCreatedAtAsc(String status);
 Optional<SocialReport> findFirstByReporterIdAndTargetTypeAndPostIdAndStatus(UUID reporterId,String targetType,UUID postId,String status);
 Optional<SocialReport> findFirstByReporterIdAndTargetTypeAndCommentIdAndStatus(UUID reporterId,String targetType,UUID commentId,String status);
 Optional<SocialReport> findFirstByReporterIdAndTargetTypeAndReportedUserIdAndStatus(UUID reporterId,String targetType,UUID reportedUserId,String status);
}
