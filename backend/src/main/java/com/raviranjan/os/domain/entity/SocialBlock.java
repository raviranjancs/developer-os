package com.raviranjan.os.domain.entity;
import jakarta.persistence.*;
import java.io.Serializable; import java.time.Instant; import java.util.UUID;
/** Social Phase D block edge; PK (blocker, blocked), no self-block (service + DB check). */
@Entity @Table(name="social_blocks", indexes={@Index(name="idx_social_blocks_blocked", columnList="blocked_id")})
public class SocialBlock {
 @Embeddable public static class Id implements Serializable {
   @Column(name="blocker_id",nullable=false) private UUID blockerId;
   @Column(name="blocked_id",nullable=false) private UUID blockedId;
  public Id(){}
  public Id(UUID blockerId, UUID blockedId){this.blockerId=blockerId; this.blockedId=blockedId;}
  public UUID getBlockerId(){return blockerId;}
  public UUID getBlockedId(){return blockedId;}
  @Override public boolean equals(Object x){return x instanceof Id o && java.util.Objects.equals(blockerId,o.blockerId) && java.util.Objects.equals(blockedId,o.blockedId);}
  @Override public int hashCode(){return java.util.Objects.hash(blockerId,blockedId);}
 }
 @EmbeddedId private Id id;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt = Instant.now();
 public SocialBlock(){}
 public SocialBlock(Id id){this.id=id;}
 public Id getId(){return id;} public void setId(Id v){id=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
}
