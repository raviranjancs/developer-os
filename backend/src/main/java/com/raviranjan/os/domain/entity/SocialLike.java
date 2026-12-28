/** Social Phase A like; PK (user, post) makes toggle idempotent. */
package com.raviranjan.os.domain.entity;
import jakarta.persistence.*;
import java.io.Serializable; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="social_likes", indexes={@Index(name="idx_social_likes_post", columnList="post_id")})
public class SocialLike {
 @Embeddable public static class Id implements Serializable {
   @Column(name="user_id",nullable=false) private UUID userId;
   @Column(name="post_id",nullable=false) private UUID postId;
  public Id(){}
  public Id(UUID userId, UUID postId){this.userId=userId; this.postId=postId; }
  public UUID getUserId(){return userId;}
  public UUID getPostId(){return postId;}
  @Override public boolean equals(Object x){return x instanceof Id o && java.util.Objects.equals(userId,o.userId) && java.util.Objects.equals(postId,o.postId);}
  @Override public int hashCode(){return java.util.Objects.hash(userId, postId);}
 }
 @EmbeddedId private Id id;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt = Instant.now();
 public SocialLike(){}
 public SocialLike(Id id){this.id=id;}
 public Id getId(){return id;} public void setId(Id v){id=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
}
