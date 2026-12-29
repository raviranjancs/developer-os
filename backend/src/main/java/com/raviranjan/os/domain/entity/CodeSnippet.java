package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="code_snippets")
public class CodeSnippet extends BaseEntity {
 @Column(name="owner_id",nullable=false) private UUID ownerId;
 @Column(nullable=false,length=160) private String title;
 @Column(nullable=false,length=40) private String language;
 @Column(length=500) private String description;
 @Column(nullable=false,columnDefinition="TEXT") private String code;
 @Column(nullable=false,length=10) private String visibility="PRIVATE";
 @Column(name="share_slug",nullable=false,unique=true,length=32) private String shareSlug;
 @Column(length=500) private String tags;
 @Column(name="deleted_at") private Instant deletedAt;
 public UUID getOwnerId(){return ownerId;} public void setOwnerId(UUID v){ownerId=v;}
 public String getTitle(){return title;} public void setTitle(String v){title=v;}
 public String getLanguage(){return language;} public void setLanguage(String v){language=v;}
 public String getDescription(){return description;} public void setDescription(String v){description=v;}
 public String getCode(){return code;} public void setCode(String v){code=v;}
 public String getVisibility(){return visibility;} public void setVisibility(String v){visibility=v;}
 public String getShareSlug(){return shareSlug;} public void setShareSlug(String v){shareSlug=v;}
 public String getTags(){return tags;} public void setTags(String v){tags=v;}
 public Instant getDeletedAt(){return deletedAt;} public void setDeletedAt(Instant v){deletedAt=v;}
}
