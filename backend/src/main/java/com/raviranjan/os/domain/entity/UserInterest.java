package com.raviranjan.os.domain.entity;
import jakarta.persistence.*;
import java.io.Serializable; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="user_interests", indexes={@Index(name="idx_user_interests_interest", columnList="interest_id")})
public class UserInterest {
 @Embeddable public static class Id implements Serializable {
  @Column(name="user_id",nullable=false) private UUID userId;
  @Column(name="interest_id",nullable=false) private UUID interestId;
  public Id(){} public Id(UUID u,UUID i){userId=u;interestId=i;}
  public UUID getUserId(){return userId;} public UUID getInterestId(){return interestId;}
  @Override public boolean equals(Object x){return x instanceof Id o&&java.util.Objects.equals(userId,o.userId)&&java.util.Objects.equals(interestId,o.interestId);}
  @Override public int hashCode(){return java.util.Objects.hash(userId,interestId);}
 }
 @EmbeddedId private Id id;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt=Instant.now();
 public UserInterest(){} public UserInterest(Id id){this.id=id;}
 public Id getId(){return id;} public void setId(Id v){id=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
}
