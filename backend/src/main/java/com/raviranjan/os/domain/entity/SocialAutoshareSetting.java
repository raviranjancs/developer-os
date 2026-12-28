/** Auto-share opt-in setting; absent row = OFF (default). Settings only in Phase A. */
package com.raviranjan.os.domain.entity;
import jakarta.persistence.*;
import java.io.Serializable; import java.time.Instant; import java.util.UUID;
@Entity @Table(name="social_autoshare_settings")
public class SocialAutoshareSetting {
 @Embeddable public static class Id implements Serializable {
   @Column(name="user_id",nullable=false) private UUID userId;
  @Enumerated(EnumType.STRING) @Column(name="source",nullable=false,length=40) private com.raviranjan.os.domain.enums.SocialEnums.AutoshareSource source;
  public Id(){}
  public Id(UUID userId, com.raviranjan.os.domain.enums.SocialEnums.AutoshareSource source){this.userId=userId; this.source=source; }
  public UUID getUserId(){return userId;}
  public com.raviranjan.os.domain.enums.SocialEnums.AutoshareSource getSource(){return source;}
  @Override public boolean equals(Object x){return x instanceof Id o && java.util.Objects.equals(userId,o.userId) && java.util.Objects.equals(source,o.source);}
  @Override public int hashCode(){return java.util.Objects.hash(userId, source);}
 }
 @EmbeddedId private Id id;
 @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt = Instant.now();
 @Column(nullable=false) private boolean enabled = false;
 @Column(name="updated_at",nullable=false) private Instant updatedAt = Instant.now();
 public boolean isEnabled(){return enabled;} public void setEnabled(boolean v){enabled=v;}
 public Instant getUpdatedAt(){return updatedAt;} public void setUpdatedAt(Instant v){updatedAt=v;}
 public SocialAutoshareSetting(){}
 public SocialAutoshareSetting(Id id){this.id=id;}
 public Id getId(){return id;} public void setId(Id v){id=v;}
 public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
}
