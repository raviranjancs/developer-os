package com.raviranjan.os.domain.entity;
import jakarta.persistence.*;
import java.io.Serializable; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="post_interests", indexes={@Index(name="idx_post_interests_interest", columnList="interest_id")})
public class PostInterest {
 @Embeddable public static class Id implements Serializable {
  @Column(name="post_id",nullable=false) private UUID postId;
  @Column(name="interest_id",nullable=false) private UUID interestId;
  public Id(){} public Id(UUID p,UUID i){postId=p;interestId=i;}
  public UUID getPostId(){return postId;} public UUID getInterestId(){return interestId;}
  @Override public boolean equals(Object x){return x instanceof Id o&&java.util.Objects.equals(postId,o.postId)&&java.util.Objects.equals(interestId,o.interestId);}
  @Override public int hashCode(){return java.util.Objects.hash(postId,interestId);}
 }
 @EmbeddedId private Id id;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt=Instant.now();
 public PostInterest(){} public PostInterest(Id id){this.id=id;}
 public Id getId(){return id;} public void setId(Id v){id=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
}
