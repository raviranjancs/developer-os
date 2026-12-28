package com.raviranjan.os.domain.entity;
import jakarta.persistence.*;
import java.io.Serializable; import java.time.Instant; import java.util.UUID;
/** Social Phase D mute edge; PK (muter, muted), no self-mute (service + DB check). */
@Entity @Table(name="social_mutes", indexes={@Index(name="idx_social_mutes_muted", columnList="muted_id")})
public class SocialMute {
 @Embeddable public static class Id implements Serializable {
   @Column(name="muter_id",nullable=false) private UUID muterId;
   @Column(name="muted_id",nullable=false) private UUID mutedId;
  public Id(){}
  public Id(UUID muterId, UUID mutedId){this.muterId=muterId; this.mutedId=mutedId;}
  public UUID getMuterId(){return muterId;}
  public UUID getMutedId(){return mutedId;}
  @Override public boolean equals(Object x){return x instanceof Id o && java.util.Objects.equals(muterId,o.muterId) && java.util.Objects.equals(mutedId,o.mutedId);}
  @Override public int hashCode(){return java.util.Objects.hash(muterId,mutedId);}
 }
 @EmbeddedId private Id id;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt = Instant.now();
 public SocialMute(){}
 public SocialMute(Id id){this.id=id;}
 public Id getId(){return id;} public void setId(Id v){id=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
}
