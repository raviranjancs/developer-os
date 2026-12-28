/** Social Phase A follow edge; PK (follower, followee), no self-follow (service + DB check). */
package com.raviranjan.os.domain.entity;
import jakarta.persistence.*;
import java.io.Serializable; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="social_follows", indexes={@Index(name="idx_social_follows_followee", columnList="followee_id")})
public class SocialFollow {
 @Embeddable public static class Id implements Serializable {
   @Column(name="follower_id",nullable=false) private UUID followerId;
   @Column(name="followee_id",nullable=false) private UUID followeeId;
  public Id(){}
  public Id(UUID followerId, UUID followeeId){this.followerId=followerId; this.followeeId=followeeId; }
  public UUID getFollowerId(){return followerId;}
  public UUID getFolloweeId(){return followeeId;}
  @Override public boolean equals(Object x){return x instanceof Id o && java.util.Objects.equals(followerId,o.followerId) && java.util.Objects.equals(followeeId,o.followeeId);}
  @Override public int hashCode(){return java.util.Objects.hash(followerId, followeeId);}
 }
 @EmbeddedId private Id id;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt = Instant.now();
 public SocialFollow(){}
 public SocialFollow(Id id){this.id=id;}
 public Id getId(){return id;} public void setId(Id v){id=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
}
