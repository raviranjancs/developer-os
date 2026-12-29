package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="latex_documents")
public class LatexDocument extends BaseEntity {
 @Column(name="owner_id",nullable=false) private UUID ownerId;
 @Column(nullable=false,length=120) private String title;
 @Column(length=50) private String template;
 @Column(nullable=false,columnDefinition="TEXT") private String content;
 @Column(name="deleted_at") private Instant deletedAt;
 public UUID getOwnerId(){return ownerId;} public void setOwnerId(UUID v){ownerId=v;}
 public String getTitle(){return title;} public void setTitle(String v){title=v;}
 public String getTemplate(){return template;} public void setTemplate(String v){template=v;}
 public String getContent(){return content;} public void setContent(String v){content=v;}
 public Instant getDeletedAt(){return deletedAt;} public void setDeletedAt(Instant v){deletedAt=v;}
}
