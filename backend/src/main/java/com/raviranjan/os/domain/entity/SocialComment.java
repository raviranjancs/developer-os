package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant; import java.util.UUID;
/** Social Phase A flat comment. Soft-deleted via deletedAt. */
@Entity @Table(name="social_comments", indexes={
 @Index(name="idx_social_comments_post_created", columnList="post_id,created_at")})
public class SocialComment extends BaseEntity {
 @Column(name="post_id",nullable=false) private UUID postId;
 @Column(name="author_id",nullable=false) private UUID authorId;
 @Column(nullable=false,columnDefinition="TEXT") private String body;
 @Column(name="deleted_at") private Instant deletedAt;
 public UUID getPostId(){return postId;} public void setPostId(UUID v){postId=v;}
 public UUID getAuthorId(){return authorId;} public void setAuthorId(UUID v){authorId=v;}
 public String getBody(){return body;} public void setBody(String v){body=v;}
 public Instant getDeletedAt(){return deletedAt;} public void setDeletedAt(Instant v){deletedAt=v;}
}
