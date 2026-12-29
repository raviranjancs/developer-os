package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.time.Instant; import java.util.UUID;
/** Phase 4 Business Portfolio: one per user, separate from developer portfolio. */
@Entity @Table(name="business_portfolios",uniqueConstraints={
 @UniqueConstraint(name="ux_business_owner",columnNames="owner_id"),
 @UniqueConstraint(name="ux_business_slug",columnNames="slug")})
public class BusinessPortfolio extends BaseEntity {
 @Column(name="owner_id",nullable=false) private UUID ownerId;
 /** Phase 10: optional linked organization; team roles grant access. */
 @Column(name="organization_id") private UUID organizationId;
 @Column(nullable=false,length=120) private String slug;
 @Column(nullable=false,length=200) private String name;
 @Column(length=300) private String tagline;
 @Column(columnDefinition="TEXT") private String about;
 @Column(length=255) private String email;
 @Column(length=50) private String phone;
 @Column(length=50) private String whatsapp;
 @Column(columnDefinition="TEXT") private String address;
 @Column(name="map_embed_url",length=1000) private String mapEmbedUrl;
 @Column(name="hours_json",columnDefinition="TEXT") private String hoursJson;
 @Column(name="sections_json",columnDefinition="TEXT") private String sectionsJson;
 @Column(name="published_snapshot",columnDefinition="TEXT") private String publishedSnapshot;
 @Column(name="published_at") private Instant publishedAt;
 public UUID getOwnerId(){return ownerId;} public void setOwnerId(UUID v){ownerId=v;}
 public UUID getOrganizationId(){return organizationId;} public void setOrganizationId(UUID v){organizationId=v;}
 public String getSlug(){return slug;} public void setSlug(String v){slug=v;}
 public String getName(){return name;} public void setName(String v){name=v;}
 public String getTagline(){return tagline;} public void setTagline(String v){tagline=v;}
 public String getAbout(){return about;} public void setAbout(String v){about=v;}
 public String getEmail(){return email;} public void setEmail(String v){email=v;}
 public String getPhone(){return phone;} public void setPhone(String v){phone=v;}
 public String getWhatsapp(){return whatsapp;} public void setWhatsapp(String v){whatsapp=v;}
 public String getAddress(){return address;} public void setAddress(String v){address=v;}
 public String getMapEmbedUrl(){return mapEmbedUrl;} public void setMapEmbedUrl(String v){mapEmbedUrl=v;}
 public String getHoursJson(){return hoursJson;} public void setHoursJson(String v){hoursJson=v;}
 public String getSectionsJson(){return sectionsJson;} public void setSectionsJson(String v){sectionsJson=v;}
 public String getPublishedSnapshot(){return publishedSnapshot;} public void setPublishedSnapshot(String v){publishedSnapshot=v;}
 public Instant getPublishedAt(){return publishedAt;} public void setPublishedAt(Instant v){publishedAt=v;}
}
