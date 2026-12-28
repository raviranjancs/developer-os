package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.util.UUID;
@Entity @Table(name="business_gallery")
public class BusinessGalleryItem extends BaseEntity {
 @Column(name="business_id",nullable=false) private UUID businessId;
 @Column(name="owner_id",nullable=false) private UUID ownerId;
 @Column(name="sort_order",nullable=false) private int sortOrder;
 @Column(name="image_url",nullable=false,length=1000) private String imageUrl;
 @Column(length=300) private String caption;

 public UUID getBusinessId(){return businessId;} public void setBusinessId(UUID v){businessId=v;}
 public UUID getOwnerId(){return ownerId;} public void setOwnerId(UUID v){ownerId=v;}
 public int getSortOrder(){return sortOrder;} public void setSortOrder(int v){sortOrder=v;}
 public String getImageUrl(){return imageUrl;} public void setImageUrl(String v){imageUrl=v;}
 public String getCaption(){return caption;} public void setCaption(String v){caption=v;}

}
