package com.raviranjan.os.domain.entity;
import com.raviranjan.os.common.BaseEntity;
import jakarta.persistence.*;
import java.util.UUID;
@Entity @Table(name="business_products")
public class BusinessProduct extends BaseEntity {
 @Column(name="business_id",nullable=false) private UUID businessId;
 @Column(name="owner_id",nullable=false) private UUID ownerId;
 @Column(name="sort_order",nullable=false) private int sortOrder;
 @Column(nullable=false,length=200) private String name;
 @Column(columnDefinition="TEXT") private String description;
 @Column(precision=12,scale=2) private java.math.BigDecimal price;
 @Column(length=10) private String currency;
 @Column(name="image_url",length=1000) private String imageUrl;

 public UUID getBusinessId(){return businessId;} public void setBusinessId(UUID v){businessId=v;}
 public UUID getOwnerId(){return ownerId;} public void setOwnerId(UUID v){ownerId=v;}
 public int getSortOrder(){return sortOrder;} public void setSortOrder(int v){sortOrder=v;}
 public String getName(){return name;} public void setName(String v){name=v;}
 public String getDescription(){return description;} public void setDescription(String v){description=v;}
 public java.math.BigDecimal getPrice(){return price;} public void setPrice(java.math.BigDecimal v){price=v;}
 public String getCurrency(){return currency;} public void setCurrency(String v){currency=v;}
 public String getImageUrl(){return imageUrl;} public void setImageUrl(String v){imageUrl=v;}

}
