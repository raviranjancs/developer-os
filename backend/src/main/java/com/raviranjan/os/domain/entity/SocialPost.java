package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import com.raviranjan.os.domain.enums.SocialEnums.*;
import jakarta.persistence.*;
import java.time.Instant; import java.util.UUID;
/** Social Phase A post. Soft-deleted via deletedAt; counters maintained
 *  transactionally by SocialService in the same tx as like/comment/save rows. */
@Entity @Table(name="social_posts", indexes={
 @Index(name="idx_social_posts_author_created", columnList="author_id,created_at"),
 @Index(name="idx_social_posts_visibility_created", columnList="visibility,created_at")})
public class SocialPost extends BaseEntity {
 @Column(name="author_id",nullable=false) private UUID authorId;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private SocialPostType type;
 @Column(columnDefinition="TEXT") private String body;
 @Column(name="image_url",columnDefinition="TEXT") private String imageUrl;
 @Column(name="code_language",length=50) private String codeLanguage;
 @Column(name="code_body",columnDefinition="TEXT") private String codeBody;
 @Column(name="project_id") private UUID projectId;
 @Column(name="link_url",length=2048) private String linkUrl;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20)
 private SocialVisibility visibility = SocialVisibility.PUBLIC;
 @Column(name="like_count",nullable=false) private int likeCount;
 @Column(name="comment_count",nullable=false) private int commentCount;
 @Column(name="save_count",nullable=false) private int saveCount;
 @Column(name="deleted_at") private Instant deletedAt;
 public UUID getAuthorId(){return authorId;} public void setAuthorId(UUID v){authorId=v;}
 public SocialPostType getType(){return type;} public void setType(SocialPostType v){type=v;}
 public String getBody(){return body;} public void setBody(String v){body=v;}
 public String getImageUrl(){return imageUrl;} public void setImageUrl(String v){imageUrl=v;}
 public String getCodeLanguage(){return codeLanguage;} public void setCodeLanguage(String v){codeLanguage=v;}
 public String getCodeBody(){return codeBody;} public void setCodeBody(String v){codeBody=v;}
 public UUID getProjectId(){return projectId;} public void setProjectId(UUID v){projectId=v;}
 public String getLinkUrl(){return linkUrl;} public void setLinkUrl(String v){linkUrl=v;}
 public SocialVisibility getVisibility(){return visibility;} public void setVisibility(SocialVisibility v){visibility=v;}
 public int getLikeCount(){return likeCount;} public void setLikeCount(int v){likeCount=v;}
 public int getCommentCount(){return commentCount;} public void setCommentCount(int v){commentCount=v;}
 public int getSaveCount(){return saveCount;} public void setSaveCount(int v){saveCount=v;}
 public Instant getDeletedAt(){return deletedAt;} public void setDeletedAt(Instant v){deletedAt=v;}
}
