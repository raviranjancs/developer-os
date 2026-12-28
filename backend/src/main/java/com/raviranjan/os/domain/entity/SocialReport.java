package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant; import java.util.UUID;
/** Social Phase D report. One OPEN report per reporter per target
 *  (partial unique indexes in V27; service returns the existing row). */
@Entity @Table(name="social_reports", indexes={
 @Index(name="idx_social_reports_status_created", columnList="status,created_at"),
 @Index(name="idx_social_reports_reporter", columnList="reporter_id,created_at")})
public class SocialReport extends BaseEntity {
 @Column(name="reporter_id",nullable=false) private UUID reporterId;
 @Column(name="target_type",nullable=false,length=20) private String targetType;
 @Column(name="post_id") private UUID postId;
 @Column(name="comment_id") private UUID commentId;
 @Column(name="reported_user_id",nullable=false) private UUID reportedUserId;
 @Column(nullable=false,length=30) private String reason;
 @Column(columnDefinition="TEXT") private String details;
 @Column(nullable=false,length=20) private String status = "OPEN";
 @Column(name="reviewed_by",length=100) private String reviewedBy;
 @Column(name="reviewed_at") private Instant reviewedAt;
 @Column(length=30) private String action;
 public UUID getReporterId(){return reporterId;} public void setReporterId(UUID v){reporterId=v;}
 public String getTargetType(){return targetType;} public void setTargetType(String v){targetType=v;}
 public UUID getPostId(){return postId;} public void setPostId(UUID v){postId=v;}
 public UUID getCommentId(){return commentId;} public void setCommentId(UUID v){commentId=v;}
 public UUID getReportedUserId(){return reportedUserId;} public void setReportedUserId(UUID v){reportedUserId=v;}
 public String getReason(){return reason;} public void setReason(String v){reason=v;}
 public String getDetails(){return details;} public void setDetails(String v){details=v;}
 public String getStatus(){return status;} public void setStatus(String v){status=v;}
 public String getReviewedBy(){return reviewedBy;} public void setReviewedBy(String v){reviewedBy=v;}
 public Instant getReviewedAt(){return reviewedAt;} public void setReviewedAt(Instant v){reviewedAt=v;}
 public String getAction(){return action;} public void setAction(String v){action=v;}
}
